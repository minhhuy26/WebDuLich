package com.dulich.ticketmanagement.controller;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.repository.UserRepository;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.EmailService;
import com.dulich.ticketmanagement.service.BookingFare;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {"app.tickets.first-departure=2000-01-01", "app.demo-data.enabled=false", "spring.jpa.hibernate.ddl-auto=none"})
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "booking.sql.tests", matches = "true")
class RoundTripBookingTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @BeforeEach
    void createTraveler() {
        users.save(new User("booking-test", "test-only", "Booking Test", "booking-test@example.invalid",
                "0900000000", UserRole.ROLE_TRAVELER));
    }

    private RequestPostProcessor traveler() {
        return user("booking-test").roles("TRAVELER");
    }

    private RequestPostProcessor cancellationAdmin() {
        if (users.findByUsername("cancel-admin").isEmpty()) {
            users.save(new User("cancel-admin", "test-only", "Cancellation Admin", "cancel-admin@example.invalid",
                    "0900000068", UserRole.ROLE_ADMIN));
        }
        return user("cancel-admin").roles("ADMIN");
    }

    @org.junit.jupiter.api.Test
    void changingHeldOutboundKeepsTheReturnAndDoesNotIssueTicketsOrExtendTheHold() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(10).atTime(8, 0);
        TripSeat outbound = seat(TransportType.TRAIN, "HELD-GO", departure, "Round A", "Round B", "01");
        TripSeat returning = seat(TransportType.TRAIN, "HELD-BACK", departure.plusDays(4), "Round B", "Round A", "01");
        TripSeat replacement = seat(TransportType.TRAIN, "HELD-NEW", departure.plusDays(1), "Round A", "Round B", "01");
        String total = singleSeatQuote(outbound).add(singleSeatQuote(returning)).toPlainString();
        String paymentStep = mvc.perform(postSingleSeat(outbound, new MockHttpSession())
                        .param("returnTicketId", returning.getId().toString()).param("roundTrip", "true")
                        .param("returnDate", returning.getDepartureTime().toLocalDate().toString())
                        .param("passengers[0].returnSeatNumber", returning.getSeatNumber())
                        .with(request -> { request.setParameter("quotedTotal", total); return request; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        assertNotNull(paymentStep);
        String code = paymentStep.split("/")[2];
        Reservation original = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        LocalDateTime deadline = original.getPaymentDeadline();
        var oldTicket = original.getTickets().stream().filter(ticket -> !ticket.getReturning()).findFirst().orElseThrow();
        mvc.perform(get("/reservations/" + code + "/cancel").with(traveler()).param("ticketId", oldTicket.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đổi chuyến chiều đi")));
        var quote = reservationService.quoteExchange(code, false, replacement.getId());
        assertTrue(quote.holding());
        assertEquals(0, quote.fee().signum());
        mvc.perform(post("/reservations/" + code + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", outbound.getId().toString()).param("quoteVersion", quote.reviewVersion())
                        .param("quotedAdjustment", quote.adjustment().toPlainString()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(paymentStep))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        Reservation changed = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(ReservationStatus.CREATED, changed.getStatus());
        assertEquals(deadline, changed.getPaymentDeadline());
        assertEquals(2, changed.getTickets().size());
        assertTrue(changed.getTickets().stream().allMatch(ticket -> ticket.getStatus() == TicketStatus.HELD
                && ticket.getTicketCode() == null && ticket.getQrCodeData() == null));
        assertEquals(java.util.Set.of(replacement.getId(), returning.getId()),
                changed.getTickets().stream().map(ticket -> ticket.getSeat().getId()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(outbound.getId()).orElseThrow().getStatus());
        assertTrue(payments.findByReservationIdOrderByTransactionTimeDesc(changed.getId()).isEmpty());
        var heldOutbound = changed.getTickets().stream().filter(ticket -> !ticket.getReturning()).findFirst().orElseThrow();
        var heldReturn = changed.getTickets().stream().filter(Ticket::getReturning).findFirst().orElseThrow();
        assertEquals(2, reservationService.quoteTicketCancellation(changed, heldOutbound.getId()).lines().size());
        var cancelReturn = reservationService.quoteTicketCancellation(changed, heldReturn.getId());
        assertEquals(1, cancelReturn.lines().size());
        assertFalse(reservationService.cancelTicket(code, heldReturn.getId(), cancelReturn.version(), null));
        em.flush();
        em.clear();
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(returning.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(replacement.getId()).orElseThrow().getStatus());
    }
    @Autowired TripSeatRepository tickets;
    @Autowired TicketStrategyFactory strategies;
    @Autowired ReservationRepository reservations;
    @Autowired TransDetailRepository payments;
    @Autowired EntityManager em;
    @Autowired com.dulich.ticketmanagement.service.ReservationService reservationService;
    @MockBean EmailService email;
    @MockBean TaskScheduler scheduler;

    private TripSeat seat(TransportType type, String code, LocalDateTime time, String from, String to, String number) {
        TripSeat t = new TripSeat();
        t.setTransportType(type);
        t.setVehicleCode(code);
        t.setVehicleName("Demo");
        t.setDeparturePlace(from);
        t.setArrivalPlace(to);
        t.setRouteInfo(from + " - " + to);
        t.setDepartureTime(time);
        t.setArrivalTime(time.plusHours(2));
        t.setSeatClass(type == TransportType.AIR ? "ECONOMY" : "SOFT_SEAT");
        t.setSeatNumber(number);
        t.setBasePrice(new BigDecimal("500000"));
        var existing=tickets.lockTripSeats(t);
        if(!existing.isEmpty()) t.setTrip(existing.get(0).getTrip());
        return tickets.saveAndFlush(t);
    }

    @org.junit.jupiter.api.Test
    void showsOvernightArrivalAndUsesCheckoutPricesForBothLegs() throws Exception {
        LocalDate day = LocalDate.now().plusDays(20);
        TripSeat out = seat(TransportType.TRAIN, "PRICE-OUT", day.atTime(8, 0), "Ga Hà Nội", "Ga Đà Nẵng", "01");
        out.setArrivalTime(day.plusDays(1).atStartOfDay());
        TripSeat back = seat(TransportType.TRAIN, "PRICE-BACK", day.plusDays(3).atTime(15, 30), "Ga Đà Nẵng", "Ga Hà Nội", "01");
        // Legacy stored totals and admin-entered fees can differ from the passenger pricing rule.
        for (TripSeat ticket : java.util.List.of(out, back)) {
            ticket.setExtraFee(BigDecimal.valueOf(15000));
        }
        em.flush();
        String arrivalDate = day.plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departurePlace", "Ga Hà Nội")
                        .param("arrivalPlace", "Ga Đà Nẵng").param("departureDate", day.toString())
                        .param("roundTrip", "true").param("returnDate", back.getDepartureTime().toLocalDate().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">00:00<")))
                .andExpect(content().string(containsString(">" + arrivalDate + "<")))
                .andExpect(content().string(containsString(">16 giờ<")))
                .andExpect(content().string(containsString("525.000")))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*data-price=\"525000(?:\\.0+)?\".*")));
        mvc.perform(get("/reservations/return").with(traveler()).with(traveler()).param("ticketId", out.getId().toString())
                        .param("returnDate", back.getDepartureTime().toLocalDate().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Giá từ 525.000 đ / khách")));
    }

    @org.junit.jupiter.api.Test
    void inventoryHasUniquePhysicalPositions() {
        LocalDateTime time=LocalDate.now().plusDays(18).atTime(9,0);
        TripSeat first=seat(TransportType.AIR,"UNIQUE-POSITION",time,"A","B","12A");
        assertNotNull(first.getTrip().getId());
        assertEquals(1,tickets.findByVehicleAndDepartureTime("UNIQUE-POSITION",time).size());
        TripSeat duplicate=new TripSeat();duplicate.setTrip(first.getTrip());duplicate.setSeatClass(first.getSeatClass());duplicate.setSeatNumber(first.getSeatNumber());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->tickets.saveAndFlush(duplicate));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void bookPayLookupAndCancelBothLegs(TransportType type) throws Exception {
        LocalDateTime time = LocalDate.now().plusDays(14).atTime(9, 0);
        LocalDate date = time.plusDays(2).toLocalDate();
        String adultOut = type == TransportType.AIR ? "5B" : "Toa 2 - Ghế 1";
        String childOut = type == TransportType.AIR ? "5C" : "Toa 2 - Ghế 2";
        String adultBack = type == TransportType.AIR ? "2C" : "Toa 4 - Giường 2";
        String childBack = type == TransportType.AIR ? "2D" : "Toa 4 - Giường 5";
        TripSeat out = seat(type, "TEST-OUT", time, "Test A", "Test B", adultOut);
        seat(type, "TEST-OUT", time, "Test A", "Test B", childOut);
        TripSeat otherClass = seat(type, "TEST-OUT", time, "Test A", "Test B", "11");
        otherClass.setSeatClass(type == TransportType.AIR ? "BUSINESS" : "SLEEPER_4");
        TripSeat back = seat(type, "TEST-BACK", date.atTime(17, 0), "Test B", "Test A", adultBack);
        TripSeat backSecond = seat(type, "TEST-BACK", date.atTime(17, 0), "Test B", "Test A", childBack);
        back.setSeatClass(otherClass.getSeatClass());
        backSecond.setSeatClass(otherClass.getSeatClass());
        em.flush();
        MockHttpSession guest = new MockHttpSession();
        mvc.perform(get("/catalog").param("type", type.name()).param("roundTrip","true")
                .param("departurePlace","Test A").param("arrivalPlace","Test B").param("returnDate", date.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("/reservations/return?")));
        mvc.perform(get("/reservations/return").with(traveler()).with(traveler()).param("ticketId", out.getId().toString())
                .param("returnDate", date.toString()).param("passengers","2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("returnTripId=" + back.getTrip().getId())))
                .andExpect(content().string(containsString("returnSeatClass=" + back.getSeatClass())));
        String form = mvc.perform(get("/reservations/book").with(traveler()).with(traveler()).param("ticketId", out.getId().toString())
                .param("returnTicketId", back.getId().toString()).param("returnDate",date.toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("passengers[1].returnSeatNumber")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var json = java.util.regex.Pattern.compile("<script[^>]*id=\"bookingSeatQuotes\"[^>]*>(.*?)</script>", java.util.regex.Pattern.DOTALL).matcher(form);
        assertTrue(json.find());
        var quotes = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json.group(1));
        var adultQuote = quotes.get(out.getId().toString()).get("ADULT");
        var quotedAdult = new BigDecimal(adultQuote.get("base").asText()).add(new BigDecimal(adultQuote.get("service").asText()));
        assertEquals(type == TransportType.AIR ? 620000 : 510000, quotedAdult.intValueExact());
        mvc.perform(get("/reservations/return").with(traveler()).with(traveler()).param("ticketId", out.getId().toString())
                .param("returnDate",date.minusDays(1).toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/reservations/return").with(traveler()).with(traveler()).param("ticketId", out.getId().toString())
                .param("returnDate",date.toString()).param("passengers","3"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.hasSize(1)));
        var posted = post("/reservations/book").param("requestKey",java.util.UUID.randomUUID().toString()).session(guest).with(traveler()).with(csrf())
                .param("ticketId", out.getId().toString()).param("returnTicketId", back.getId().toString())
                .param("tripId", out.getTrip().getId().toString()).param("seatClass", out.getSeatClass())
                .param("returnTripId", back.getTrip().getId().toString()).param("returnSeatClass", back.getSeatClass())
                .param("roundTrip","true").param("returnDate",date.toString()).param("transportType",type.name())
                .param("departurePlace","Test A").param("arrivalPlace","Test B").param("vehicleCode","TEST-OUT")
                .param("departureDate",time.toLocalDate().toString()).param("customerName","Demo")
                .param("customerPhone","0900000000").param("customerEmail","demo@example.invalid")
                .param("quotedTotal", type == TransportType.AIR ? "2142500" : "1702500");
        for (int i = 0; i < 2; i++) {
            String key = "passengers[" + i + "].";
            posted.param(key + "fullName", i == 0 ? "Demo Mot" : "Demo Hai").param(key + "idCard","001200001234")
                    .param(key + "title", "MALE").param(key + "birthDate", time.toLocalDate().minusYears(i == 0 ? 30 : 8).toString())
                    .param(key + "passengerType", i == 0 ? "ADULT" : "CHILD")
                    .param(key + "seatNumber",i == 0 ? adultOut : childOut).param(key + "returnSeatNumber",i == 0 ? adultBack : childBack);
        }
        mvc.perform(posted).andExpect(status().isOk())
                .andExpect(model().attribute("errorMessage", containsString("Chọn người đi kèm từ đủ 18 tuổi")));
        assertEquals(TicketStatus.AVAILABLE, out.getStatus());
        assertEquals(TicketStatus.AVAILABLE, back.getStatus());
        posted.param("passengers[1].accompanyingPassengerIndex", "0");
        String paymentStep = mvc.perform(posted).andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        assertTrue(paymentStep.endsWith("/payment-step"));
        mvc.perform(get("/catalog").param("type", type.name()).param("departurePlace", "Test A").param("arrivalPlace", "Test B"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Còn 1 chỗ")))
                .andExpect(content().string(containsString("Hết chỗ")))
                .andExpect(content().string(containsString("disabled>Chọn →</button>")));
        mvc.perform(get("/reservations/book").with(traveler()).param("tripId", out.getTrip().getId().toString())
                .param("seatClass", out.getSeatClass()))
                .andExpect(status().isBadRequest());
        String detail = paymentStep.substring(0, paymentStep.lastIndexOf('/'));
        em.flush();
        em.clear();
        String code = detail.substring(detail.lastIndexOf('/') + 1);
        Reservation order = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(4, order.getTickets().size());
        assertEquals(2, order.getPassengerCount());
        assertEquals(5, order.getDiscountRate());
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(type == TransportType.AIR ? 2142500 : 1702500)));
        var reviewResult = mvc.perform(get(paymentStep).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-countdown-target=")))
                .andExpect(content().string(containsString("Xác nhận và thanh toán")))
                .andExpect(content().string(containsString("id=\"payment-outbound\"")))
                .andExpect(content().string(containsString("id=\"payment-inbound\"")))
                .andExpect(content().string(containsString("data-payment-passenger-price=\"base\">500.000 đ")))
                .andExpect(content().string(containsString("data-payment-leg-total=\"outbound\">" +
                        (type == TransportType.AIR ? "1.071.250 đ" : "851.250 đ"))))
                .andExpect(content().string(containsString("data-payment-leg-total=\"inbound\">" +
                        (type == TransportType.AIR ? "1.071.250 đ" : "851.250 đ"))))
                .andExpect(content().string(containsString("Tổng thanh toán cả nhóm")))
                .andExpect(content().string(containsString("data-payment-seat-warning=\"inbound\"")))
                .andExpect(content().string(containsString("data-warning-message>Chiều về · DEMO HAI ("
                        + childBack + ") và DEMO MOT (" + adultBack + ") có chỗ không liền nhau.")))
                .andExpect(content().string(containsString("data-payment-price=\"service\"")))
                .andExpect(content().string(containsString("simulatePayment"))).andReturn();
        var review = (com.dulich.ticketmanagement.service.PaymentReview) reviewResult.getModelAndView().getModel().get("paymentReview");
        assertEquals(java.util.List.of(adultOut, childOut), review.legs().get(0).tickets().stream()
                .map(row -> row.ticket().getCustomerSeatLabel()).toList());
        assertEquals(java.util.List.of(adultBack, childBack), review.legs().get(1).tickets().stream()
                .map(row -> row.ticket().getCustomerSeatLabel()).toList());
        assertEquals(1, review.seatWarnings().size());
        assertTrue(review.seatWarnings().get(0).returning());
        for (var leg : review.legs()) {
            assertNull(leg.tickets().get(0).companionName());
            assertEquals("DEMO MOT", leg.tickets().get(1).companionName());
            assertNull(leg.tickets().get(1).sharedSeatNumber());
        }
        assertNotEquals(review.legs().get(0).tickets().get(0).fareLabel(), review.legs().get(1).tickets().get(0).fareLabel());
        assertEquals(0, review.discount().compareTo(BigDecimal.valueOf(87500)));
        assertEquals(0, order.getTotalAmount().compareTo(
                review.base().add(review.service()).add(review.seat()).add(review.baggage()).subtract(review.discount())));
        assertEquals(0, review.recordedDifference().signum());
        mvc.perform(get("/my-bookings").session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-booking-status=\"CREATED\"")))
                .andExpect(content().string(containsString("data-booking-action=\"pay\"")))
                .andExpect(content().string(containsString("data-booking-action=\"cancel\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-booking-action=\"print\""))));
        mvc.perform(post("/payments/process").session(guest).with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "VNPAY"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        var issued = reservations.findByBookingCodeWithTickets(code).orElseThrow().getTickets();
        var transactions = payments.findByReservationIdOrderByTransactionTimeDesc(order.getId());
        assertEquals(1, transactions.size());
        assertEquals(PaymentStatus.SUCCESS, transactions.get(0).getPaymentStatus());
        assertEquals(0, order.getTotalAmount().compareTo(transactions.get(0).getAmount()));
        var codes = new HashSet<String>();
        var qrPayloads = new HashSet<String>();
        for (var t : issued) {
            assertEquals(TicketStatus.ISSUED,t.getStatus());
            assertTrue(codes.add(t.getTicketCode()));
            assertTrue(t.getQrCodeData().startsWith("data:image/png;base64,"));
            byte[] png = Base64.getDecoder().decode(t.getQrCodeData().substring(t.getQrCodeData().indexOf(',') + 1));
            var bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(
                    ImageIO.read(new ByteArrayInputStream(png)))));
            String payload = new QRCodeReader().decode(bitmap).getText();
            assertTrue(qrPayloads.add(payload));
            assertTrue(payload.startsWith("ETICKET:" + t.getTicketCode() + "|BOOKING:" + code + "|"));
            assertTrue(payload.contains("|PASSENGER:" + t.getPassengerName() + "|"));
            assertTrue(payload.endsWith("|ROUTE:" + t.getRouteInfo() + "|LEG:" + (t.getReturning() ? "INBOUND" : "OUTBOUND")));
        }
        mvc.perform(get(detail).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"issued-outbound\"")))
                .andExpect(content().string(containsString("id=\"issued-inbound\"")))
                .andExpect(content().string(containsString("href=\"#issued-outbound\"")))
                .andExpect(content().string(containsString("href=\"#issued-inbound\"")))
                .andExpect(content().string(containsString("In vé này")))
                .andExpect(content().string(containsString("data-issued-companion>DEMO MOT")))
                .andExpect(content().string(containsString("alt=\"Mã QR Code Vé Điện Tử · Chiều đi · DEMO MOT\"")))
                .andExpect(content().string(containsString("alt=\"Mã QR Code Vé Điện Tử · Chiều về · DEMO HAI\"")))
                .andExpect(content().string(containsString("In vé điện tử")));
        mvc.perform(get("/my-bookings").session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-booking-status=\"CONFIRMED\"")))
                .andExpect(content().string(containsString("TEST-OUT")))
                .andExpect(content().string(containsString("TEST-BACK")))
                .andExpect(content().string(containsString(detail + "?print=true")))
                .andExpect(content().string(containsString(detail + "/exchange?returning=true")))
                .andExpect(content().string(containsString("data-booking-action=\"cancel\"")));
        mvc.perform(get(detail).param("print", "true").session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-print-tickets=\"true\"")));
        TripSeat revisedOutbound = tickets.findById(out.getId()).orElseThrow();
        LocalDateTime revisedDeparture = LocalDateTime.now().minusHours(2).withSecond(0).withNano(0);
        revisedOutbound.setScheduleChange(revisedDeparture, "Đổi giờ kiểm thử");
        em.flush();
        mvc.perform(get("/my-bookings").session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã đổi giờ")))
                .andExpect(content().string(containsString(revisedDeparture.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")))))
                .andExpect(content().string(containsString("data-booking-action=\"exchange-return\"")))
                .andExpect(content().string(containsString("data-booking-action=\"print\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-booking-action=\"exchange-out\""))))
                .andExpect(content().string(containsString("data-booking-action=\"cancel\"")));
        revisedOutbound.setScheduleChange(null, null);
        em.flush();
        var other = new MockHttpSession();
        mvc.perform(get(detail).param("print", "true").session(other))
                .andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(post("/my-bookings/lookup").session(other).with(csrf()).param("phone","0900000000"))
                .andExpect(view().name("customer/guest_lookup")).andExpect(model().attributeDoesNotExist("foundReservations"));
        mvc.perform(post("/my-bookings/lookup").session(other).with(csrf()).param("phone","0900000000").param("code",code))
                .andExpect(view().name("customer/guest_lookup"));
        String lookup = "/my-bookings/lookup/result/" + code;
        mvc.perform(get(lookup).session(other)).andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(post("/my-bookings/lookup").session(guest).with(traveler()).with(csrf())
                        .param("phone", "0909999999").param("code", code))
                .andExpect(view().name("customer/guest_lookup")).andExpect(model().attributeExists("errorMessage"));
        mvc.perform(post("/my-bookings/lookup").session(guest).with(traveler()).with(csrf())
                        .param("phone", "+84 900-000-000").param("code", code.toLowerCase(java.util.Locale.ROOT)))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(lookup));
        mvc.perform(get(lookup).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(content().string(containsString("data-lookup-status=\"CONFIRMED\"")))
                .andExpect(content().string(containsString("TEST-OUT")))
                .andExpect(content().string(containsString("TEST-BACK")))
                .andExpect(content().string(containsString("Mã QR Code Vé Điện Tử · Chiều về · DEMO HAI")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("001200001234"))));
        mvc.perform(post(detail + "/cancel").session(other).with(csrf()).param("phone", "0900000000"))
                .andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(get(detail + "/cancel").session(other))
                .andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail + "/cancel"));
        var childOutTicket = issued.stream().filter(t -> !t.getReturning() && t.getPassengerType() == PassengerType.CHILD)
                .findFirst().orElseThrow();
        String childId = childOutTicket.getId().toString();
        var preview = mvc.perform(get(detail + "/cancel").session(guest).with(traveler()).param("ticketId", childId))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Gửi yêu cầu hủy cả hai chiều")))
                .andExpect(content().string(containsString("Đổi chuyến chiều đi")))
                .andExpect(content().string(containsString("Tiền hoàn mô phỏng dự kiến"))).andReturn();
        var quote = (com.dulich.ticketmanagement.service.TicketCancellationQuote) preview.getModelAndView().getModel().get("ticketQuote");
        assertEquals(2, quote.lines().size());
        revisedOutbound.setScheduleChange(LocalDateTime.now().plusHours(2), "Cập nhật giờ khởi hành");
        em.flush();
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf()).param("ticketId", childId)
                        .param("quoteVersion", quote.version()).param("reason", "Đổi kế hoạch"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail + "/cancel?ticketId=" + childId))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(ReservationStatus.CONFIRMED, reservations.findByBookingCode(code).orElseThrow().getStatus());
        assertEquals(TicketStatus.ISSUED, tickets.findById(out.getId()).orElseThrow().getStatus());
        revisedOutbound.setScheduleChange(null, null);
        em.flush();
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf()).param("ticketId", childId)
                        .param("quoteVersion", quote.version()).param("reason", "Đổi kế hoạch"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail)).andExpect(flash().attributeExists("successMessage"));
        assertEquals(1, payments.findByReservationIdOrderByTransactionTimeDesc(order.getId()).size());
        assertTrue(issued.stream().allMatch(t -> t.getStatus() == TicketStatus.ISSUED));
        mvc.perform(get(detail).with(traveler())).andExpect(content().string(containsString("Chờ duyệt hủy")));
        var pending = reservationService.pendingTicketCancellations().get(0);
        assertEquals(2, pending.tickets().size());
        String decision = "/admin/ticket-cancellations/" + code + "/" + pending.key();
        mvc.perform(post(decision).with(user("operator").roles("OPERATOR")).with(csrf()).param("approve", "true"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/ticket-cancellations").with(cancellationAdmin())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đổi kế hoạch")));
        mvc.perform(post(decision).with(cancellationAdmin()).with(csrf()).param("approve", "true"))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post(decision).with(cancellationAdmin()).with(csrf()).param("approve", "true"))
                .andExpect(flash().attributeExists("errorMessage"));
        Reservation afterChild = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(ReservationStatus.CONFIRMED, afterChild.getStatus());
        assertEquals(2, afterChild.getTickets().size());
        assertTrue(afterChild.getTickets().stream().allMatch(t -> t.getPassengerType() == PassengerType.ADULT));
        var adult = afterChild.getTickets().stream().filter(t -> !t.getReturning()).findFirst().orElseThrow();
        var adultCancelQuote = reservationService.quoteTicketCancellation(afterChild, adult.getId());
        reservationService.cancelTicket(code, adult.getId(), adultCancelQuote.version(), "Không tiếp tục chuyến đi");
        var lastRequest = reservationService.pendingTicketCancellations().get(0);
        mvc.perform(post("/admin/ticket-cancellations/" + code + "/" + lastRequest.key()).with(cancellationAdmin())
                        .with(csrf()).param("approve", "true"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get(detail).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-issued-ticket"))))
                .andExpect(content().string(containsString("Lịch sử vé của đơn")));
        mvc.perform(get(lookup).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-lookup-status=\"CANCELLED\"")))
                .andExpect(content().string(containsString("TEST-OUT")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data:image/png;base64,"))));
        mvc.perform(get("/my-bookings").session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-booking-status=\"CANCELLED\"")))
                .andExpect(content().string(containsString("data-booking-action=\"view\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-booking-action=\"cancel\""))));
        em.flush();
        em.clear();
        for (var ticket : issued) {
            TripSeat free = tickets.findById(ticket.getSeat().getId()).orElseThrow();
            assertEquals(TicketStatus.AVAILABLE, free.getStatus());
            assertNull(free.getReservation());
        }
        var refunds = payments.findByReservationIdOrderByTransactionTimeDesc(order.getId()).stream()
                .filter(transaction -> transaction.getPaymentStatus() == PaymentStatus.REFUNDED).toList();
        assertEquals(2, refunds.size());
        assertEquals(0, quote.refund().add(adultCancelQuote.refund()).compareTo(
                refunds.stream().map(t -> t.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add)));
        assertTrue(refunds.stream().allMatch(refund -> refund.getPaymentCode().startsWith("DEMO-REFUND-")
                && refund.getPaymentMethod() == PaymentMethod.VNPAY));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void changesOnlyTheWarnedHeldSeatAndRepricesBeforePayment(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(15).atTime(8, 0);
        boolean air = type == TransportType.AIR;
        TripSeat out = seat(type, "ADJ-OUT", departure, "Demo A", "Demo B", air ? "3D" : "Toa 1 - Ghế 1");
        TripSeat outChild = seat(type, "ADJ-OUT", departure, "Demo A", "Demo B", air ? "3F" : "Toa 1 - Ghế 2");
        LocalDateTime returnTime = departure.plusDays(2);
        TripSeat back = seat(type, "ADJ-BACK", returnTime, "Demo B", "Demo A", air ? "2C" : "Toa 3 - Giường 1");
        TripSeat backChild = seat(type, "ADJ-BACK", returnTime, "Demo B", "Demo A", air ? "2D" : "Toa 3 - Giường 7");
        TripSeat nearby = seat(type, "ADJ-BACK", returnTime, "Demo B", "Demo A", air ? "2A" : "Toa 3 - Giường 2");
        for (TripSeat position : java.util.List.of(out, outChild, back, backChild, nearby)) {
            position.setSeatClass(air ? "BUSINESS" : position.getTrip().getId().equals(out.getTrip().getId()) ? "HARD_SEAT" : "SLEEPER_6");
        }
        nearby.setBasePrice(new BigDecimal("540000"));
        em.flush();

        var strategy = strategies.getStrategy(type);
        BigDecimal before = roundTripAdultFare(out, false).add(roundTripAdultFare(back, false))
                .add(BookingFare.quote(outChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total())
                .add(BookingFare.quote(backChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total());
        BigDecimal changedFare = BookingFare.quote(nearby, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total();
        MockHttpSession session = new MockHttpSession();
        String step = mvc.perform(postSingleSeat(out, session, "0900000000", out.getSeatNumber())
                        .param("roundTrip", "true").param("returnTicketId", back.getId().toString())
                        .param("returnDate", returnTime.toLocalDate().toString())
                        .param("passengers[0].returnSeatNumber", back.getSeatNumber())
                        .param("passengers[1].fullName", "Demo Tre").param("passengers[1].title", "FEMALE")
                        .param("passengers[1].birthDate", departure.toLocalDate().minusYears(8).toString())
                        .param("passengers[1].passengerType", "CHILD").param("passengers[1].accompanyingPassengerIndex", "0")
                        .param("passengers[1].seatNumber", outChild.getSeatNumber())
                        .param("passengers[1].returnSeatNumber", backChild.getSeatNumber())
                        .with(request -> { request.setParameter("quotedTotal", before.toPlainString()); return request; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = step.split("/")[2];
        String change = "/reservations/" + code + "/seat-change";
        em.flush();
        em.clear();
        Reservation held = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        LocalDateTime deadline = held.getPaymentDeadline();
        Ticket ticket = held.getTickets().stream().filter(t -> t.getReturning() && t.getPassengerType() == PassengerType.CHILD)
                .findFirst().orElseThrow();
        String ticketId = ticket.getId().toString();
        String target = change + "?ticketId=" + ticketId;
        mvc.perform(get(step).session(session).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString(target)));
        mvc.perform(get(target).with(user("other-traveler").roles("TRAVELER")))
                .andExpect(redirectedUrl("/my-bookings"));
        mvc.perform(get(target).session(session).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đổi ghế chiều về")))
                .andExpect(content().string(containsString("data-nearby=\"true\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-seat-pair"))));

        for (TripSeat invalid : java.util.List.of(outChild, back)) {
            mvc.perform(heldSeatChange(change, ticket, invalid, changedFare, session))
                    .andExpect(status().isSeeOther()).andExpect(redirectedUrl(target)).andExpect(flash().attributeExists("errorMessage"));
        }
        mvc.perform(heldSeatChange(change, ticket, nearby, BigDecimal.ZERO, session))
                .andExpect(status().isSeeOther()).andExpect(flash().attribute("errorMessage", containsString("Giá chỗ vừa thay đổi")));
        assertEquals(TicketStatus.HELD, tickets.findById(backChild.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(nearby.getId()).orElseThrow().getStatus());
        BigDecimal total = before.subtract(ticket.getFinalPrice()).add(changedFare);
        mvc.perform(heldSeatChange(change, ticket, nearby, changedFare, session))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(step + "#checkout-payment"));
        em.flush();
        em.clear();

        var changed = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(deadline, changed.getPaymentDeadline());
        assertEquals(0, changed.getTotalAmount().compareTo(total));
        assertEquals(TicketStatus.HELD, tickets.findById(outChild.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(nearby.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(backChild.getId()).orElseThrow().getStatus());
        mvc.perform(get(step).session(session).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-payment-seat-warning"))));
        mvc.perform(post("/payments/process").session(session).with(traveler()).with(csrf())
                        .param("bookingCode", code).param("reviewedAmount", before.toPlainString()))
                .andExpect(status().isSeeOther()).andExpect(flash().attribute("errorMessage", containsString("Tổng tiền đã thay đổi")));
        assertTrue(payments.findByReservationIdOrderByTransactionTimeDesc(changed.getId()).isEmpty());
        mvc.perform(post("/payments/process").session(session).with(traveler()).with(csrf())
                        .param("bookingCode", code).param("reviewedAmount", total.toPlainString()))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        assertEquals(TicketStatus.ISSUED, tickets.findById(nearby.getId()).orElseThrow().getStatus());
        mvc.perform(get(target).session(session).with(traveler())).andExpect(redirectedUrl(step));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder heldSeatChange(
            String path, Ticket ticket, TripSeat replacement, BigDecimal price, MockHttpSession session) {
        return post(path).session(session).with(traveler()).with(csrf()).param("ticketId", ticket.getId().toString())
                .param("previousSeatId", ticket.getSeat().getId().toString())
                .param("replacementId", replacement.getId().toString()).param("quotedFare", price.toPlainString());
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void fallbackFareRepricesOnlySelectedLegAndKeepsEnoughPlacesForWholeGroup(TransportType type) throws Exception {
        boolean air = type == TransportType.AIR;
        String originalClass = air ? "BUSINESS" : "HARD_SEAT";
        String newClass = air ? "ECONOMY" : "SOFT_SEAT";
        LocalDateTime day = LocalDate.now().plusDays(13).atTime(10, 0);
        LocalDateTime backTime = day.plusDays(1);
        TripSeat out = seat(type, "FARE-MOVE-OUT", day, "Fare A", "Fare B", air ? "2A" : "Toa 1 - Ghế 1");
        TripSeat outChild = seat(type, "FARE-MOVE-OUT", day, "Fare A", "Fare B", air ? "2C" : "Toa 1 - Ghế 2");
        TripSeat back = seat(type, "FARE-MOVE-BACK", backTime, "Fare B", "Fare A", air ? "3A" : "Toa 1 - Ghế 1");
        TripSeat backChild = seat(type, "FARE-MOVE-BACK", backTime, "Fare B", "Fare A", air ? "3D" : "Toa 1 - Ghế 3");
        TripSeat newAdult = seat(type, "FARE-MOVE-BACK", backTime, "Fare B", "Fare A", air ? "5B" : "Toa 2 - Ghế 2");
        TripSeat newChild = seat(type, "FARE-MOVE-BACK", backTime, "Fare B", "Fare A", air ? "5C" : "Toa 2 - Ghế 3");
        TripSeat onlyOne = seat(type, "FARE-MOVE-BACK", backTime, "Fare B", "Fare A", air ? "1A" : "Toa 3 - Giường 1");
        onlyOne.setSeatClass(air ? "FIRST" : "SLEEPER_6");
        for (TripSeat seat : java.util.List.of(out, outChild, back, backChild)) seat.setSeatClass(originalClass);
        for (TripSeat seat : java.util.List.of(newAdult, newChild)) {
            seat.setSeatClass(newClass);
            seat.setBasePrice(new BigDecimal(air ? "300000" : "800000"));
        }
        em.flush();

        var strategy = strategies.getStrategy(type);
        var oldLeg = roundTripAdultFare(back, false).add(BookingFare.quote(backChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total())
                .add(BookingFare.sharedSeat(back, strategy).withDiscount(5).total());
        var before = oldLeg.add(roundTripAdultFare(out, false)).add(BookingFare.quote(outChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total())
                .add(BookingFare.sharedSeat(out, strategy).withDiscount(5).total());
        MockHttpSession session = new MockHttpSession();
        String step = mvc.perform(postSingleSeat(out, session, "0900000000", out.getSeatNumber())
                        .param("roundTrip", "true").param("returnTicketId", back.getId().toString())
                        .param("returnDate", backTime.toLocalDate().toString()).param("passengers[0].returnSeatNumber", back.getSeatNumber())
                        .param("passengers[1].fullName", "Demo Tre").param("passengers[1].title", "FEMALE")
                        .param("passengers[1].birthDate", day.toLocalDate().minusYears(8).toString())
                        .param("passengers[1].passengerType", "CHILD").param("passengers[1].accompanyingPassengerIndex", "0")
                        .param("passengers[1].seatNumber", outChild.getSeatNumber()).param("passengers[1].returnSeatNumber", backChild.getSeatNumber())
                        .param("passengers[2].fullName", "Demo Em").param("passengers[2].title", "MALE")
                        .param("passengers[2].birthDate", day.toLocalDate().minusYears(1).toString())
                        .param("passengers[2].passengerType", "INFANT").param("passengers[2].accompanyingPassengerIndex", "0")
                        .with(request -> { request.setParameter("quotedTotal", before.toPlainString()); return request; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = step.split("/")[2];
        String path = "/reservations/" + code;
        em.flush();
        em.clear();
        var held = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        var child = held.getTickets().stream().filter(Ticket::getReturning).filter(t -> t.getPassengerType() == PassengerType.CHILD)
                .findFirst().orElseThrow();
        var deadline = held.getPaymentDeadline();
        var oldOutbound = held.getTickets().stream().filter(t -> !t.getReturning()).map(Ticket::getId).toList();
        var result = mvc.perform(get(path + "/seat-change").param("ticketId", child.getId().toString()).session(session).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Hạng khác trên chuyến này · Chiều về")))
                .andExpect(content().string(containsString("data-fare-difference>" + (air ? "Giảm " : "Tăng "))))
                .andReturn();
        var options = (com.dulich.ticketmanagement.service.HeldSeatChangeService.Options) result.getModelAndView().getModel().get("change");
        assertTrue(options.alternatives().isEmpty());
        assertEquals(1, options.fareAlternatives().size());
        var choice = options.fareAlternatives().get(0);
        assertEquals(newClass, choice.plan().trip().getSeatClass());
        assertEquals(air, choice.plan().adjacent());
        assertEquals(back.getTrip().getId(), choice.plan().trip().getTrip().getId());
        assertEquals(0, choice.difference().compareTo(choice.plan().total().subtract(oldLeg)));
        assertEquals(0, choice.groupTotal().compareTo(before.add(choice.difference())));

        mvc.perform(post(path + "/seat-change-trip").with(traveler()).with(csrf()).session(session)
                        .param("ticketId", child.getId().toString()).param("replacementFare", newClass)
                        .param("reviewVersion", "stale"))
                .andExpect(status().isSeeOther()).andExpect(flash().attribute("errorMessage", containsString("vừa thay đổi")));
        assertEquals(TicketStatus.HELD, tickets.findById(back.getId()).orElseThrow().getStatus());
        mvc.perform(post(path + "/seat-change-trip").with(traveler()).with(csrf()).session(session)
                        .param("ticketId", child.getId().toString()).param("replacementFare", newClass)
                        .param("reviewVersion", choice.version()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(step + "#checkout-payment"));
        em.flush();
        em.clear();
        var changed = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(backTime, changed.getReturnDate());
        assertEquals(deadline, changed.getPaymentDeadline());
        assertEquals(oldOutbound, changed.getTickets().stream().filter(t -> !t.getReturning()).map(Ticket::getId).toList());
        assertEquals(0, changed.getTotalAmount().compareTo(choice.groupTotal()));
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(back.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(backChild.getId()).orElseThrow().getStatus());
        var returning = changed.getTickets().stream().filter(Ticket::getReturning).toList();
        assertEquals(3, returning.size());
        assertTrue(returning.stream().allMatch(t -> t.getSeatClass().equals(newClass)));
        assertTrue(returning.stream().allMatch(t -> t.getSeat().getTrip().getId().equals(back.getTrip().getId())));
        assertEquals(2, returning.stream().filter(Ticket::occupiesSeat).count());
        var infant = returning.stream().filter(Ticket::isSharingSeat).findFirst().orElseThrow();
        assertEquals(choice.plan().companionSeat(), infant.getSeatNumber());
        assertEquals("DEMO", infant.getAccompanyingTicket().getPassengerName());
        var updated = mvc.perform(get(step).session(session).with(traveler())).andExpect(status().isOk()).andReturn();
        var review = (com.dulich.ticketmanagement.service.PaymentReview) updated.getModelAndView().getModel().get("paymentReview");
        assertEquals(air ? 0 : 1, review.seatWarnings().size());
        mvc.perform(post("/payments/process").with(traveler()).with(csrf()).session(session)
                        .param("bookingCode", code).param("reviewedAmount", choice.groupTotal().toPlainString()))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void alternativeTripMovesOnlyChosenLegAndRetainsTheGroup(TransportType type) throws Exception {
        boolean air = type == TransportType.AIR;
        LocalDateTime day = LocalDate.now().plusDays(13).atTime(11, 0);
        LocalDateTime backTime = day.plusDays(1);
        String fare = air ? "BUSINESS" : "HARD_SEAT";
        String nearOne = air ? "2A" : "Toa 1 - Ghế 1";
        String nearTwo = air ? "2C" : "Toa 1 - Ghế 2";
        String across = air ? "2D" : "Toa 1 - Ghế 3";
        TripSeat out = seat(type, "ALT-OUT", day, "Alt A", "Alt B", nearOne);
        TripSeat outChild = seat(type, "ALT-OUT", day, "Alt A", "Alt B", nearTwo);
        TripSeat back = seat(type, "ALT-BACK", backTime, "Alt B", "Alt A", nearOne);
        TripSeat backChild = seat(type, "ALT-BACK", backTime, "Alt B", "Alt A", across);
        TripSeat next = seat(type, "ALT-NEXT", backTime.plusDays(5), "Alt B", "Alt A", nearOne);
        TripSeat nextChild = seat(type, "ALT-NEXT", backTime.plusDays(5), "Alt B", "Alt A", nearTwo);
        TripSeat wrong = seat(type, "ALT-CLASS", backTime.plusHours(1), "Alt B", "Alt A", nearOne);
        TripSeat wrongChild = seat(type, "ALT-CLASS", backTime.plusHours(1), "Alt B", "Alt A", nearTwo);
        TripSeat split = seat(type, "ALT-SPLIT", backTime.plusHours(2), "Alt B", "Alt A", nearOne);
        TripSeat splitChild = seat(type, "ALT-SPLIT", backTime.plusHours(2), "Alt B", "Alt A", across);
        TripSeat early = seat(type, "ALT-EARLY", day.plusHours(1), "Alt B", "Alt A", nearOne);
        TripSeat earlyChild = seat(type, "ALT-EARLY", day.plusHours(1), "Alt B", "Alt A", nearTwo);
        for (TripSeat seat : java.util.List.of(out, outChild, back, backChild, next, nextChild, split, splitChild, early, earlyChild)) {
            seat.setSeatClass(fare);
        }
        wrong.setSeatClass(air ? "FIRST" : "SOFT_SEAT");
        wrongChild.setSeatClass(wrong.getSeatClass());
        next.setBasePrice(new BigDecimal("680000"));
        em.flush();

        var strategy = strategies.getStrategy(type);
        var oldTotal = roundTripAdultFare(out, false).add(roundTripAdultFare(back, false))
                .add(BookingFare.quote(outChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total())
                .add(BookingFare.quote(backChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total())
                .add(BookingFare.sharedSeat(out, strategy).withDiscount(5).total()).add(BookingFare.sharedSeat(back, strategy).withDiscount(5).total());
        MockHttpSession session = new MockHttpSession();
        var draft = postSingleSeat(out, session, "0900000000", out.getSeatNumber())
                .param("roundTrip", "true").param("returnTicketId", back.getId().toString())
                .param("returnDate", backTime.toLocalDate().toString()).param("passengers[0].returnSeatNumber", back.getSeatNumber())
                .param("passengers[1].fullName", "Demo Tre").param("passengers[1].title", "FEMALE")
                .param("passengers[1].birthDate", day.toLocalDate().minusYears(8).toString())
                .param("passengers[1].passengerType", "CHILD").param("passengers[1].accompanyingPassengerIndex", "0")
                .param("passengers[1].seatNumber", outChild.getSeatNumber()).param("passengers[1].returnSeatNumber", backChild.getSeatNumber())
                .param("passengers[2].fullName", "Demo Em").param("passengers[2].title", "MALE")
                .param("passengers[2].birthDate", day.toLocalDate().minusYears(1).toString())
                .param("passengers[2].passengerType", "INFANT").param("passengers[2].accompanyingPassengerIndex", "0")
                .with(request -> { request.setParameter("quotedTotal", oldTotal.toPlainString()); return request; });
        String step = mvc.perform(draft).andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = step.split("/")[2];
        em.flush();
        em.clear();
        var held = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        var child = held.getTickets().stream().filter(Ticket::getReturning).filter(t -> t.getPassengerType() == PassengerType.CHILD)
                .findFirst().orElseThrow();
        var deadline = held.getPaymentDeadline();
        var oldOutbound = held.getTickets().stream().filter(t -> !t.getReturning()).map(Ticket::getId).toList();
        var passengers = held.getTickets().stream().map(t -> t.getPassenger().getId()).collect(java.util.stream.Collectors.toSet());
        String path = "/reservations/" + code;
        var view = mvc.perform(get(path + "/seat-change").param("ticketId", child.getId().toString()).session(session).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chuyến khác cùng hạng · Chiều về")))
                .andExpect(content().string(containsString("ALT-NEXT"))).andReturn();
        var options = (com.dulich.ticketmanagement.service.HeldSeatChangeService.Options) view.getModelAndView().getModel().get("change");
        assertTrue(options.noNearbyPair());
        assertEquals(1, options.alternatives().size());
        assertTrue(options.fareAlternatives().isEmpty());
        var choice = options.alternatives().get(0);
        assertEquals(next.getTrip().getId(), choice.plan().trip().getTrip().getId());

        mvc.perform(post(path + "/seat-change-trip").with(traveler()).with(csrf()).session(session)
                        .param("ticketId", child.getId().toString()).param("replacementTripId", next.getTrip().getId().toString())
                        .param("reviewVersion", "stale"))
                .andExpect(status().isSeeOther()).andExpect(flash().attribute("errorMessage", containsString("vừa thay đổi")));
        assertEquals(TicketStatus.HELD, tickets.findById(back.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(next.getId()).orElseThrow().getStatus());

        mvc.perform(post(path + "/seat-change-trip").with(traveler()).with(csrf()).session(session)
                        .param("ticketId", child.getId().toString()).param("replacementTripId", next.getTrip().getId().toString())
                        .param("reviewVersion", choice.version()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(step + "#checkout-payment"));
        em.flush();
        em.clear();
        var changed = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(backTime.plusDays(5), changed.getReturnDate());
        assertEquals(deadline, changed.getPaymentDeadline());
        assertEquals(oldOutbound, changed.getTickets().stream().filter(t -> !t.getReturning()).map(Ticket::getId).toList());
        assertEquals(passengers, changed.getTickets().stream().map(t -> t.getPassenger().getId()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(0, changed.getTotalAmount().compareTo(choice.groupTotal()));
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(back.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(backChild.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(next.getId()).orElseThrow().getStatus());
        var infant = changed.getTickets().stream().filter(Ticket::getReturning).filter(Ticket::isSharingSeat).findFirst().orElseThrow();
        assertEquals(choice.plan().companionSeat(), infant.getSeatNumber());
        assertFalse(infant.occupiesSeat());
        mvc.perform(post("/payments/process").with(traveler()).with(csrf()).session(session)
                        .param("bookingCode", code).param("reviewedAmount", choice.groupTotal().toPlainString()))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get(path).with(traveler()).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("ALT-NEXT")))
                .andExpect(content().string(containsString("ALT-OUT")));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void changesBothHeldSeatsWhenOnlyAnotherPairIsAvailableAndMovesSharedInfant(TransportType type) throws Exception {
        boolean air = type == TransportType.AIR;
        LocalDateTime departure = LocalDate.now().plusDays(12).atTime(9, 0);
        LocalDateTime returning = departure.plusDays(2);
        TripSeat out = seat(type, "PAIR-OUT", departure, "Demo A", "Demo B", air ? "4B" : "Toa 1 - Ghế 1");
        TripSeat outChild = seat(type, "PAIR-OUT", departure, "Demo A", "Demo B", air ? "4C" : "Toa 1 - Ghế 2");
        TripSeat back = seat(type, "PAIR-BACK", returning, "Demo B", "Demo A", air ? "2A" : "Toa 3 - Giường 1");
        TripSeat backChild = seat(type, "PAIR-BACK", returning, "Demo B", "Demo A", air ? "2D" : "Toa 3 - Giường 7");
        TripSeat first = seat(type, "PAIR-BACK", returning, "Demo B", "Demo A", air ? "3A" : "Toa 3 - Giường 8");
        TripSeat second = seat(type, "PAIR-BACK", returning, "Demo B", "Demo A", air ? "3C" : "Toa 3 - Giường 9");
        for (TripSeat position : java.util.List.of(back, backChild, first, second)) {
            position.setSeatClass(air ? "BUSINESS" : "SLEEPER_6");
        }
        first.setBasePrice(new BigDecimal("600000"));
        second.setBasePrice(new BigDecimal("620000"));
        em.flush();
        var strategy = strategies.getStrategy(type);
        var childOutFare = BookingFare.quote(outChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total();
        var childBackFare = BookingFare.quote(backChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total();
        var sharedBack = BookingFare.sharedSeat(back, strategy).withDiscount(5).total();
        var oldBackTotal = roundTripAdultFare(back, false).add(childBackFare).add(sharedBack);
        var before = roundTripAdultFare(out, false).add(childOutFare).add(BookingFare.sharedSeat(out, strategy).withDiscount(5).total()).add(oldBackTotal);
        MockHttpSession session = new MockHttpSession();
        String step = mvc.perform(postSingleSeat(out, session, "0900000000", out.getSeatNumber())
                        .param("roundTrip", "true").param("returnTicketId", back.getId().toString())
                        .param("returnDate", returning.toLocalDate().toString())
                        .param("passengers[0].returnSeatNumber", back.getSeatNumber())
                        .param("passengers[1].fullName", "Demo Tre").param("passengers[1].title", "FEMALE")
                        .param("passengers[1].birthDate", departure.toLocalDate().minusYears(8).toString())
                        .param("passengers[1].passengerType", "CHILD").param("passengers[1].accompanyingPassengerIndex", "0")
                        .param("passengers[1].seatNumber", outChild.getSeatNumber()).param("passengers[1].returnSeatNumber", backChild.getSeatNumber())
                        .param("passengers[2].fullName", "Demo Em").param("passengers[2].title", "FEMALE")
                        .param("passengers[2].birthDate", departure.toLocalDate().minusYears(1).toString())
                        .param("passengers[2].passengerType", "INFANT").param("passengers[2].accompanyingPassengerIndex", "0")
                        .with(request -> { request.setParameter("quotedTotal", before.toPlainString()); return request; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = step.split("/")[2];
        String path = "/reservations/" + code + "/seat-change";
        em.flush();
        em.clear();
        var held = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        var original = held.getTickets().stream().filter(Ticket::getReturning).filter(t -> t.getPassengerType() == PassengerType.CHILD)
                .findFirst().orElseThrow();
        var deadline = held.getPaymentDeadline();
        String target = path + "?ticketId=" + original.getId();
        var result = mvc.perform(get(target).session(session).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đổi cả hai ghế")))
                .andExpect(content().string(containsString("data-seat-pair"))).andReturn();
        var options = (com.dulich.ticketmanagement.service.HeldSeatChangeService.Options) result.getModelAndView().getModel().get("change");
        assertEquals(1, options.pairs().size());
        assertTrue(options.quotes().values().stream().noneMatch(com.dulich.ticketmanagement.service.HeldSeatChangeService.ChangeQuote::nearby));
        var pair = options.pairs().get(0);
        assertEquals(java.util.Set.of(first.getId(), second.getId()), java.util.Set.of(pair.childId(), pair.companionId()));
        TripSeat newAdult = tickets.findById(pair.companionId()).orElseThrow();
        TripSeat newChild = tickets.findById(pair.childId()).orElseThrow();
        BigDecimal newFare = roundTripAdultFare(newAdult, false).add(BookingFare.quote(newChild, PassengerType.CHILD, false, 0, strategy).withDiscount(5).total())
                .add(BookingFare.sharedSeat(newAdult, strategy).withDiscount(5).total());
        assertEquals(0, pair.fare().compareTo(newFare));
        assertEquals(0, pair.groupTotal().compareTo(before.subtract(oldBackTotal).add(newFare)));

        for (Long invalid : java.util.List.of(back.getId(), outChild.getId(), pair.childId())) {
            mvc.perform(heldSeatChange(path, original, newChild, pair.fare(), session)
                            .param("previousCompanionSeatId", back.getId().toString()).param("companionReplacementId", invalid.toString()))
                    .andExpect(status().isSeeOther()).andExpect(redirectedUrl(target)).andExpect(flash().attributeExists("errorMessage"));
        }
        em.clear();
        assertEquals(TicketStatus.HELD, tickets.findById(back.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(backChild.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(first.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(second.getId()).orElseThrow().getStatus());
        mvc.perform(heldSeatChange(path, original, newChild, pair.fare(), session)
                        .param("previousCompanionSeatId", back.getId().toString()).param("companionReplacementId", pair.companionId().toString()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(step + "#checkout-payment"));
        em.flush();
        em.clear();

        var changed = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(6, changed.getTickets().size());
        assertEquals(3, changed.getTicketHistory().stream().filter(t -> t.getStatus() == TicketStatus.REPLACED).count());
        assertEquals(deadline, changed.getPaymentDeadline());
        assertEquals(0, changed.getTotalAmount().compareTo(pair.groupTotal()));
        assertEquals(TicketStatus.HELD, tickets.findById(out.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(outChild.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(back.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(backChild.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(first.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(second.getId()).orElseThrow().getStatus());
        var infant = changed.getTickets().stream().filter(Ticket::getReturning).filter(Ticket::isSharingSeat).findFirst().orElseThrow();
        assertFalse(infant.occupiesSeat());
        assertEquals(pair.companionSeat(), infant.getSeatNumber());
        assertEquals(pair.companionId(), infant.getAccompanyingTicket().getSeat().getId());
        mvc.perform(get(step).session(session).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-payment-seat-warning"))));
        mvc.perform(post("/payments/process").session(session).with(traveler()).with(csrf())
                        .param("bookingCode", code).param("reviewedAmount", pair.groupTotal().toPlainString()))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/reservations/" + code).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ngồi chung chỗ " + pair.companionSeat())));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void showsCompanionsSeatOnSharedInfantTicketForEachLeg(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(9).atTime(10, 0);
        TripSeat outbound = seat(type, "SHARED-OUT", departure, "Demo A", "Demo B", "01");
        TripSeat inbound = seat(type, "SHARED-BACK", departure.plusDays(2), "Demo B", "Demo A", "04");
        MockHttpSession session = new MockHttpSession();
        var strategy = strategies.getStrategy(type);
        BigDecimal total = roundTripAdultFare(outbound, false).add(roundTripAdultFare(inbound, false))
                .add(BookingFare.sharedSeat(outbound, strategy).withDiscount(5).total()).add(BookingFare.sharedSeat(inbound, strategy).withDiscount(5).total());
        String paymentStep = mvc.perform(postSingleSeat(outbound, session, "0900000000", "01")
                        .param("roundTrip", "true").param("returnTicketId", inbound.getId().toString())
                        .param("returnDate", inbound.getDepartureTime().toLocalDate().toString())
                        .param("passengers[0].returnSeatNumber", "04")
                        .param("passengers[1].fullName", "Em Be Demo").param("passengers[1].title", "FEMALE")
                        .param("passengers[1].birthDate", departure.toLocalDate().minusYears(1).toString())
                        .param("passengers[1].passengerType", "INFANT").param("passengers[1].accompanyingPassengerIndex", "0")
                        .with(request -> { request.setParameter("quotedTotal", total.toPlainString()); return request; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = paymentStep.split("/")[2];
        em.flush();
        em.clear();
        var result = mvc.perform(get(paymentStep).session(session).with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-payment-companion>DEMO")))
                .andReturn();
        var review = (com.dulich.ticketmanagement.service.PaymentReview) result.getModelAndView().getModel().get("paymentReview");
        assertTrue(review.seatWarnings().isEmpty());
        for (int i = 0; i < 2; i++) {
            var infant = review.legs().get(i).tickets().get(1);
            assertEquals("DEMO", infant.companionName());
            assertEquals(i == 0 ? "01" : "04", infant.sharedSeatNumber());
            assertFalse(infant.ticket().occupiesSeat());
        }

        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        mvc.perform(get("/reservations/" + code).param("print", "true").with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-issued-companion>DEMO")))
                .andExpect(content().string(containsString("data-issued-seat>Ngồi chung chỗ 01")))
                .andExpect(content().string(containsString("data-issued-seat>Ngồi chung chỗ 04")));

        // Old shared tickets identify the companion through their original same-leg link.
        var issued = reservations.findByBookingCodeWithTickets(code).orElseThrow().getTickets();
        issued.stream().filter(Ticket::isSharingSeat).forEach(ticket -> ticket.getPassenger().setAccompanyingPassengerSequence(null));
        em.flush();
        em.clear();
        mvc.perform(get("/reservations/" + code).with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-issued-companion>DEMO")))
                .andExpect(content().string(containsString("data-issued-seat>Ngồi chung chỗ 01")))
                .andExpect(content().string(containsString("data-issued-seat>Ngồi chung chỗ 04")));
    }

    @org.junit.jupiter.api.Test
    void simulationDoesNotIssueTicketsAfterTheHoldExpires() throws Exception {
        LocalDateTime time = LocalDate.now().plusDays(20).atTime(9, 0);
        TripSeat seat = seat(TransportType.AIR, "DECLINE-FLT", time, "Decline A", "Decline B", "12A");
        MockHttpSession guest = new MockHttpSession();
        String bookingCode = holdSingleSeat(seat, guest);
        em.flush();
        em.clear();
        Reservation held = reservations.findByBookingCode(bookingCode).orElseThrow();
        held.setHoldExpiresAt(LocalDateTime.now().minusMinutes(1));
        em.flush();
        mvc.perform(get("/my-bookings").session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-booking-status=\"EXPIRED\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-booking-action=\"pay\""))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-booking-action=\"cancel\""))));
        mvc.perform(post("/payments/process").session(guest).with(traveler()).with(csrf())
                        .param("bookingCode", bookingCode).param("paymentMethod", "VNPAY"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(ReservationStatus.CANCELLED, reservations.findByBookingCode(bookingCode).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(seat.getId()).orElseThrow().getStatus());
        var expiredPayments=payments.findByReservationIdOrderByTransactionTimeDesc(held.getId());
        assertEquals(1,expiredPayments.size());assertEquals(PaymentStatus.FAILED,expiredPayments.get(0).getPaymentStatus());
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void cancellingOneHeldTicketReleasesOnlyItsSeatAndUpdatesPayment(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(9).atTime(9, 0);
        TripSeat first = seat(type, "PARTIAL-HOLD", departure, "Cancel A", "Cancel B", "01");
        TripSeat second = seat(type, "PARTIAL-HOLD", departure, "Cancel A", "Cancel B", "02");
        var strategy = strategies.getStrategy(type);
        BigDecimal remainingFare = BookingFare.quote(second, PassengerType.ADULT, false, 0, strategy).total();
        BigDecimal total = BookingFare.quote(first, PassengerType.ADULT, false, 0, strategy).total().add(remainingFare);
        String location = mvc.perform(postSingleSeat(first, new MockHttpSession())
                        .param("passengers[1].fullName", "HANH KHACH HAI")
                        .param("passengers[1].idCard", "012345678902").param("passengers[1].title", "MALE")
                        .param("passengers[1].passengerType", "ADULT")
                        .param("passengers[1].birthDate", departure.toLocalDate().minusYears(30).toString())
                        .param("passengers[1].seatNumber", second.getSeatNumber())
                        .with(request -> {
                            request.setParameter("passengers[0].seatNumber", first.getSeatNumber());
                            request.setParameter("quotedTotal", total.toPlainString());
                            return request;
                        })).andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        assertNotNull(location);
        assertTrue(location.endsWith("/payment-step"), location);
        String code = location.split("/")[2];
        String detail = "/reservations/" + code;
        Reservation held = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        Ticket selected = held.getTickets().stream().filter(ticket -> ticket.getSeat().getId().equals(first.getId()))
                .findFirst().orElseThrow();
        String ticketId = selected.getId().toString();
        var review = mvc.perform(get(detail + "/cancel").with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hủy từng vé đang giữ")))
                .andExpect(content().string(containsString(">Hủy toàn bộ đơn</button>"))).andReturn();
        var quote = reservationService.quoteTicketCancellation(held, selected.getId());

        mvc.perform(post(detail + "/cancel").with(user("another").roles("TRAVELER")).with(csrf())
                        .param("ticketId", ticketId).param("quoteVersion", quote.version()))
                .andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(post(detail + "/cancel").with(traveler()).with(csrf())
                        .param("ticketId", ticketId).param("quoteVersion", quote.version()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post(detail + "/cancel").with(traveler()).with(csrf())
                        .param("ticketId", ticketId).param("quoteVersion", quote.version()))
                .andExpect(flash().attributeExists("errorMessage"));
        em.flush();
        em.clear();

        Reservation partial = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(ReservationStatus.CREATED, partial.getStatus());
        assertEquals(1, partial.getPassengerCount());
        assertEquals(1, partial.getTickets().size());
        assertEquals(2, partial.getTicketHistory().size());
        assertEquals(0, remainingFare.compareTo(partial.getTotalAmount()));
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(first.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(second.getId()).orElseThrow().getStatus());
        assertTrue(payments.findByReservationIdOrderByTransactionTimeDesc(partial.getId()).isEmpty());

        mvc.perform(post("/payments/process").with(traveler()).with(csrf()).param("bookingCode", code)
                        .param("paymentMethod", "CASH").param("reviewedAmount", total.toPlainString()))
                .andExpect(flash().attributeExists("errorMessage"));
        mvc.perform(post("/payments/process").with(traveler()).with(csrf()).param("bookingCode", code)
                        .param("paymentMethod", "CASH").param("reviewedAmount", remainingFare.toPlainString()))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        Reservation paid = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(ReservationStatus.CONFIRMED, paid.getStatus());
        assertEquals(TicketStatus.ISSUED, paid.getTickets().get(0).getStatus());
        var cancelled = paid.getTicketHistory().stream().filter(ticket -> ticket.getId().equals(selected.getId()))
                .findFirst().orElseThrow();
        assertEquals(TicketStatus.CANCELLED, cancelled.getStatus());
        assertNull(cancelled.getQrCodeData());
        assertEquals(0, remainingFare.compareTo(payments.findByReservationIdOrderByTransactionTimeDesc(paid.getId()).get(0).getAmount()));
    }

    @org.junit.jupiter.api.Test
    void simulatedCheckoutIssuesOneQrTicketAndRecordsOnePaymentOnRetry() throws Exception {
        TripSeat seat = seat(TransportType.TRAIN, "LOCAL-DEMO", LocalDate.now().plusDays(20).atTime(8, 0),
                "Ga Hà Nội", "Ga Đà Nẵng", "01");
        MockHttpSession guest = new MockHttpSession();
        String code = holdSingleSeat(seat, guest);
        String detail = "/reservations/" + code;
        mvc.perform(get(detail).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Mô phỏng thanh toán")));

        mvc.perform(post("/payments/process").session(guest).with(traveler()).param("bookingCode", code))
                .andExpect(status().isForbidden());
        mvc.perform(post("/payments/process").session(new MockHttpSession()).with(csrf()).param("bookingCode", code))
                .andExpect(redirectedUrl("/my-bookings/lookup"));
        assertEquals(ReservationStatus.CREATED, reservations.findByBookingCode(code).orElseThrow().getStatus());

        mvc.perform(post("/payments/process").session(guest).with(traveler()).with(csrf()).param("bookingCode", code)
                        .param("paymentMethod", "BANK_TRANSFER").param("amount", "1"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        Reservation issued = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(ReservationStatus.CONFIRMED, issued.getStatus());
        var issuedSeat = issued.getTickets().get(0);
        assertEquals(TicketStatus.ISSUED, issuedSeat.getStatus());
        assertTrue(issuedSeat.getQrCodeData().startsWith("data:image/"));
        mvc.perform(get(detail).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Mã QR Code Vé Điện Tử")));

        mvc.perform(post("/payments/process").session(guest).with(traveler()).with(csrf()).param("bookingCode", code)
                        .param("paymentMethod", "BANK_TRANSFER"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail))
                .andExpect(flash().attributeExists("successMessage"));
        var transactions = payments.findByReservationIdOrderByTransactionTimeDesc(issued.getId());
        assertEquals(1, transactions.size());
        var payment = transactions.get(0);
        assertEquals(PaymentMethod.BANK_TRANSFER, payment.getPaymentMethod());
        assertTrue(payment.getTransactionReference().startsWith("SIM-"));
        assertEquals(PaymentStatus.SUCCESS, payment.getPaymentStatus());
        assertEquals(0, issued.getTotalAmount().compareTo(payment.getAmount()));

        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("simulateFailure", "true"))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(ReservationStatus.CONFIRMED, reservations.findByBookingCode(code).orElseThrow().getStatus());
        assertEquals(1, payments.findByReservationIdOrderByTransactionTimeDesc(issued.getId()).size());

        Long ticketId = issuedSeat.getId();
        var quote = reservationService.quoteTicketCancellation(issued, ticketId);
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf())
                        .param("ticketId", ticketId.toString()).param("quoteVersion", quote.version()).param("reason", "Đổi lịch"))
                .andExpect(redirectedUrl(detail));
        var pending = reservationService.pendingTicketCancellations().get(0);
        mvc.perform(post("/admin/ticket-cancellations/" + code + "/" + pending.key()).with(cancellationAdmin()).with(csrf())
                        .param("approve", "false")).andExpect(flash().attributeExists("successMessage"));
        assertEquals(TicketStatus.ISSUED, tickets.findById(seat.getId()).orElseThrow().getStatus());
        assertEquals(1, payments.findByReservationIdOrderByTransactionTimeDesc(issued.getId()).size());
        mvc.perform(get(detail).with(traveler()))
                .andExpect(content().string(containsString("Yêu cầu hủy đã bị từ chối")));
        em.flush();
        em.clear();
        reservationService.cancelTicket(code, ticketId, quote.version(), "Yêu cầu mới");
        var retried = reservationService.pendingTicketCancellations().get(0);
        assertNotEquals(pending.key(), retried.key());
        mvc.perform(post("/admin/ticket-cancellations/" + code + "/" + retried.key()).with(cancellationAdmin()).with(csrf())
                        .param("approve", "true")).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(seat.getId()).orElseThrow().getStatus());
        var refund = payments.findByReservationIdOrderByTransactionTimeDesc(issued.getId()).stream()
                .filter(transaction -> transaction.getPaymentStatus() == PaymentStatus.REFUNDED)
                .findFirst().orElseThrow();
        assertEquals(PaymentMethod.BANK_TRANSFER, refund.getPaymentMethod());
        assertTrue(refund.getPaymentCode().startsWith("DEMO-REFUND-"));
        mvc.perform(get("/my-bookings/transactions").with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hoàn tiền vé")))
                .andExpect(content().string(containsString(refund.getPaymentCode())))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Chuyển khoản ngân hàng"))));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void staffScheduleChangeAndCustomerExchangeKeepInventoryAndQrConsistent(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(9).atTime(9, 0);
        TripSeat original = seat(type, "OPS-1", departure, "Ops A", "Ops B", "01");
        TripSeat neighboringSeat = seat(type, "OPS-1", departure, "Ops A", "Ops B", "02");
        TripSeat replacement = seat(type, "OPS-2", departure.plusDays(1), "Ops A", "Ops B", "01");
        replacement.setExtraFee(new BigDecimal("45000"));
        TripSeat lowerFare = seat(type, "OPS-LOW", departure.plusDays(2), "Ops A", "Ops B", "01");
        lowerFare.setBasePrice(new BigDecimal("100000"));
        TripSeat zeroDifference = seat(type, "OPS-ZERO", departure.plusDays(3), "Ops A", "Ops B", "01");
        zeroDifference.setBasePrice(new BigDecimal(type == TransportType.AIR ? "438000" : "474500"));
        TripSeat otherRoute = seat(type, "OPS-OTHER", departure.plusDays(1), "Ops A", "Ops C", "01");
        if (type == TransportType.AIR) {
            java.util.List.of(original, neighboringSeat, replacement, lowerFare, zeroDifference, otherRoute)
                    .forEach(seat -> seat.setSeatClass("BUSINESS"));
        }
        em.flush();
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", original.getId().toString()))
                .andExpect(status().isOk()).andExpect(view().name("reservation/booking_form"));
        mvc.perform(get("/admin/tickets/rules").with(traveler())).andExpect(status().isForbidden());
        mvc.perform(get("/admin/tickets").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Lịch vận hành")));
        mvc.perform(get("/admin/tickets/rules").param("type", type.name()).with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Lưu quy tắc")));
        mvc.perform(get("/admin/users").with(user("operator").roles("OPERATOR"))).andExpect(status().isForbidden());

        MockHttpSession session = new MockHttpSession();
        String code = holdSingleSeat(original, session);
        String detail = "/reservations/" + code;
        mvc.perform(post("/payments/process").session(session).with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "BANK_TRANSFER"))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        String oldQr = tickets.findById(original.getId()).orElseThrow().getQrCodeData();

        LocalDateTime delayed = departure.plusHours(3);
        mvc.perform(post("/admin/tickets/{id}/schedule", original.getId()).with(user("operator").roles("OPERATOR"))
                        .with(csrf()).param("departure", delayed.toString()).param("notice", "Điều chỉnh giờ thử nghiệm"))
                .andExpect(redirectedUrl("/admin/tickets")).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        assertEquals(delayed, tickets.findById(neighboringSeat.getId()).orElseThrow().getEffectiveDepartureTime());
        mvc.perform(get(detail).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Điều chỉnh giờ thử nghiệm")));
        mvc.perform(get(detail + "/exchange").with(user("another").roles("TRAVELER")))
                .andExpect(redirectedUrl("/my-bookings"));
        mvc.perform(get(detail + "/exchange").with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chọn chuyến mới cùng tuyến")))
                .andExpect(content().string(containsString("data-exchange-choice=\"" + replacement.getId() + "\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("replacementId=" + otherRoute.getId()))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Xác nhận đổi vé"))));
        mvc.perform(get(detail + "/exchange").with(traveler()).param("replacementId", lowerFare.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Số tiền hoàn mô phỏng")));
        mvc.perform(get(detail + "/exchange").with(traveler()).param("replacementId", zeroDifference.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Không phát sinh chênh lệch")));
        var quoteView = mvc.perform(get(detail + "/exchange").with(traveler()).param("replacementId", replacement.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Số tiền trả thêm mô phỏng")))
                .andExpect(content().string(containsString("Xác nhận đổi vé"))).andReturn();
        var quote = (com.dulich.ticketmanagement.service.ReservationService.ExchangeQuote) quoteView.getModelAndView().getModel().get("quote");
        String oldVersion = quote.reviewVersion();
        String amount = type == TransportType.AIR ? "107000" : "70500";
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", "1"))
                .andExpect(flash().attributeExists("errorMessage"));
        TripSeat moved = tickets.findById(replacement.getId()).orElseThrow();
        moved.setScheduleChange(moved.getDepartureTime().plusMinutes(30), "Đổi giờ chuyến thay thế");
        em.flush();
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", amount)
                        .param("quoteVersion", oldVersion))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(TicketStatus.ISSUED, tickets.findById(original.getId()).orElseThrow().getStatus());
        String currentVersion = reservationService.quoteExchange(code, false, replacement.getId()).reviewVersion();
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", amount)
                        .param("quoteVersion", currentVersion))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        TripSeat freed = tickets.findById(original.getId()).orElseThrow();
        TripSeat issued = tickets.findById(replacement.getId()).orElseThrow();
        assertEquals(TicketStatus.AVAILABLE, freed.getStatus());
        assertNull(freed.getQrCodeData());
        assertNull(freed.getReservation());
        assertEquals(TicketStatus.ISSUED, issued.getStatus());
        var currentTicket=issued.getTickets().stream().filter(t->t.getStatus()==TicketStatus.ISSUED).findFirst().orElseThrow();
        long exchangedOrderId = currentTicket.getReservation().getId();
        assertEquals(0,new BigDecimal("45000").compareTo(currentTicket.getExtraFee()));
        BigDecimal expectedFare=type==TransportType.AIR?new BigDecimal("665000"):new BigDecimal("555000");
        assertEquals(0,expectedFare.compareTo(currentTicket.getFinalPrice()));
        assertEquals(0,expectedFare.compareTo(currentTicket.getReservation().getTotalAmount()));
        assertNotEquals(oldQr, issued.getQrCodeData());
        assertEquals(code, issued.getReservation().getBookingCode());
        assertEquals(2, payments.findByReservationIdOrderByTransactionTimeDesc(issued.getReservation().getId()).size());
        var history=issued.getReservation().getTicketHistory();
        assertEquals(2,history.size());
        assertTrue(history.stream().anyMatch(t->t.getStatus()==TicketStatus.REPLACED && oldQr.equals(t.getQrCodeData())));
        assertNotNull(issued.getTickets().stream().filter(t->t.getStatus()==TicketStatus.ISSUED).findFirst().orElseThrow().getPreviousTicket());
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", amount))
                .andExpect(flash().attributeExists("errorMessage"));
        var refundQuote = reservationService.quoteExchange(code, false, lowerFare.getId());
        assertTrue(refundQuote.adjustment().signum() < 0);
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", lowerFare.getId().toString())
                        .param("previousSeatId", replacement.getId().toString())
                        .param("quotedAdjustment", refundQuote.adjustment().toPlainString()).param("quoteVersion", refundQuote.reviewVersion()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail));
        var refund = payments.findByReservationIdOrderByTransactionTimeDesc(exchangedOrderId).stream()
                .filter(transaction -> transaction.getPaymentStatus() == PaymentStatus.REFUNDED).findFirst().orElseThrow();
        assertEquals(0, refundQuote.adjustment().abs().compareTo(refund.getAmount()));
        mvc.perform(get("/my-bookings/transactions").with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Thanh toán vé")))
                .andExpect(content().string(containsString("Thu chênh lệch đổi vé")))
                .andExpect(content().string(containsString("Hoàn chênh lệch đổi vé")))
                .andExpect(content().string(containsString(refund.getPaymentCode())));
    }

    @org.junit.jupiter.api.Test
    void customerHistoryIncludesNoCostExchangeAndOnlyOwnedData() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(9).atTime(9, 0);
        TripSeat original = seat(TransportType.AIR, "HISTORY-A", departure, "History A", "History B", "01");
        TripSeat replacement = seat(TransportType.AIR, "HISTORY-B", departure.plusDays(1), "History A", "History B", "01");
        original.setSeatClass("BUSINESS");
        replacement.setSeatClass("BUSINESS");
        replacement.setBasePrice(new BigDecimal("438000"));
        em.flush();
        String booking = holdSingleSeat(original, new MockHttpSession());
        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", booking).param("paymentMethod", "CASH"))
                .andExpect(flash().attributeExists("successMessage"));
        var quote = reservationService.quoteExchange(booking, false, replacement.getId());
        assertEquals(0, quote.adjustment().signum());
        mvc.perform(post("/reservations/" + booking + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", "0")
                        .param("quoteVersion", quote.reviewVersion()))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        Reservation order = reservations.findByBookingCodeWithTickets(booking).orElseThrow();
        var active = order.getTickets().get(0);
        assertEquals(1, payments.findByReservationIdOrderByTransactionTimeDesc(order.getId()).size());
        mvc.perform(get("/my-bookings/transactions").with(traveler()).param("exchanges", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(active.getPreviousTicket().getTicketCode())))
                .andExpect(content().string(containsString(active.getTicketCode())));
        users.save(new User("history-other", "test-only", "Other Customer", "history-other@example.invalid",
                "0900000001", UserRole.ROLE_TRAVELER));
        for (String exchanges : java.util.List.of("false", "true")) {
            mvc.perform(get("/my-bookings/transactions").with(user("history-other").roles("TRAVELER"))
                            .param("exchanges", exchanges))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString(booking))));
        }
        mvc.perform(get("/my-bookings/transactions").with(anonymous())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/my-bookings/transactions").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void holdsNinePassengersAndNineInfantsWithCorrectSeatDemand(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(9).atTime(9, 0);
        boolean separate = type == TransportType.TRAIN;
        int requiredSeats = separate ? 18 : 9;
        var cabin = new java.util.ArrayList<TripSeat>();
        for (int i = 1; i <= requiredSeats; i++) {
            cabin.add(seat(type, "PARTY-9", departure, "Party A", "Party B", "%02d".formatted(i)));
        }
        var form = postSingleSeat(cabin.get(0), new MockHttpSession());
        var strategy = strategies.getStrategy(type);
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < 9; i++) {
            TripSeat adultSeat = cabin.get(i);
            String adult = "passengers[" + i + "].";
            if (i > 0) {
                form.param(adult + "fullName", "HANH KHACH").param(adult + "idCard", "01234567890" + i)
                        .param(adult + "title", "MALE").param(adult + "passengerType", "ADULT")
                        .param(adult + "birthDate", departure.toLocalDate().minusYears(25).toString())
                        .param(adult + "seatNumber", adultSeat.getSeatNumber());
            }
            total = total.add(BookingFare.quote(adultSeat, PassengerType.ADULT, false, 0, strategy).withDiscount(10).total());
            String infant = "passengers[" + (i + 9) + "].";
            form.param(infant + "fullName", "EM BE").param(infant + "title", "FEMALE").param(infant + "passengerType", "INFANT")
                    .param(infant + "birthDate", departure.toLocalDate().minusYears(1).toString())
                    .param(infant + "accompanyingPassengerIndex", Integer.toString(i))
                    .param(infant + "separateSeat", Boolean.toString(separate))
                    .param(infant + "seatNumber", separate ? cabin.get(i + 9).getSeatNumber() : "SHARED");
            total = total.add(separate ? BookingFare.quote(cabin.get(i + 9), PassengerType.CHILD, false, 0, strategy).withDiscount(10).total()
                    : BookingFare.sharedSeat(adultSeat, strategy).withDiscount(10).total());
        }
        String quote = total.toPlainString();
        String location = mvc.perform(form.with(request -> {
                    request.setParameter("quotedTotal", quote);
                    request.setParameter("passengers[0].seatNumber", cabin.get(0).getSeatNumber());
                    return request;
                })).andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        assertNotNull(location);
        assertTrue(location.endsWith("/payment-step"), location);
        em.flush();
        em.clear();
        var order = reservations.findByBookingCodeWithTickets(location.split("/")[2]).orElseThrow();
        assertEquals(18, order.getPassengerCount());
        assertEquals(10, order.getDiscountRate());
        assertEquals(requiredSeats, order.getTickets().stream().filter(Ticket::occupiesSeat).count());
    }

    @org.junit.jupiter.api.Test
    void updatedAirRulesChangeFareAndEnforceLimitAcrossSeats() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(10).atTime(7, 0);
        TripSeat first = seat(TransportType.AIR, "QUOTA-FLT", departure, "Limit A", "Limit B", "01");
        TripSeat second = seat(TransportType.AIR, "QUOTA-FLT", departure, "Limit A", "Limit B", "02");
        mvc.perform(post("/admin/tickets/rules").with(user("operator").roles("OPERATOR")).with(csrf())
                        .param("type", "AIR").param("serviceFee", "70000.25").param("early", "10")
                        .param("standard", "30").param("exchange", "12")
                        .param("advanceHours", "48").param("advanceSeats", "1"))
                .andExpect(redirectedUrl("/admin/tickets/rules?type=AIR")).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/admin/tickets").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("570.000,25 đ")));
        mvc.perform(get("/catalog").param("type","AIR").param("departureDate",departure.toLocalDate().toString())
                        .param("departurePlace","Limit A").param("arrivalPlace","Limit B"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("570.000,25")));
        MockHttpSession session = new MockHttpSession();
        String code = holdSingleSeat(first, session);
        assertEquals(0, new BigDecimal("570000.25").compareTo(reservations.findByBookingCode(code).orElseThrow().getTotalAmount()));
        mvc.perform(postSingleSeat(second, session))
                .andExpect(view().name("reservation/booking_form"))
                .andExpect(model().attribute("errorMessage", containsString("đợt mở bán sớm")));
        assertEquals(1, java.util.stream.Stream.of(first, second)
                .filter(seat -> seat.getStatus() == TicketStatus.AVAILABLE).count());
        mvc.perform(get("/reservations/book").with(traveler()).with(traveler()).param("ticketId", second.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attribute("enoughSeats", false));
        mvc.perform(get("/catalog").param("type", "AIR").param("departureDate", departure.toLocalDate().toString())
                        .param("departurePlace", "Limit A").param("arrivalPlace", "Limit B"))
                .andExpect(status().isOk()).andExpect(model().attribute("tickets", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/policies")).andExpect(status().isOk())
                .andExpect(content().string(containsString("70.000,25 đ/khách")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Cố định 120.000"))));
    }

    @org.junit.jupiter.api.Test
    void trainTooCloseToDepartureIsNotOffered() throws Exception {
        LocalDateTime departure = LocalDateTime.now().plusMinutes(20);
        TripSeat train = seat(TransportType.TRAIN, "QA-LATE-TRAIN", departure, "Late A", "Late B", "01");
        mvc.perform(get("/reservations/book").with(traveler()).with(traveler()).param("ticketId", train.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attribute("enoughSeats", false));
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departureDate", departure.toLocalDate().toString())
                        .param("departurePlace", "Late A").param("arrivalPlace", "Late B"))
                .andExpect(status().isOk()).andExpect(model().attribute("tickets", org.hamcrest.Matchers.empty()));
    }

    @org.junit.jupiter.api.Test
    void paymentOfExpiredHoldCommitsCancellationAndReleasesSeatsImmediately() throws Exception {
        var position=seat(TransportType.AIR,"EXPIRED-PAY",LocalDateTime.now().plusDays(3),"Expiry A","Expiry B","01");
        var session=new MockHttpSession();String code=holdSingleSeat(position,session);
        var order=reservations.findByBookingCode(code).orElseThrow();order.setHoldExpiresAt(LocalDateTime.now().minusSeconds(5));em.flush();
        mvc.perform(get("/reservations/" + code + "/cancel").session(session).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đơn đã hết hạn giữ chỗ")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Xác nhận hủy giữ chỗ"))));
        for(int i=0;i<2;i++){
            mvc.perform(post("/payments/process").session(session).with(traveler()).with(csrf())
                    .param("bookingCode",code).param("paymentMethod","VNPAY"))
                    .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("errorMessage"));
        }
        em.flush();em.clear();order=reservations.findByBookingCode(code).orElseThrow();
        assertEquals(ReservationStatus.CANCELLED,order.getStatus());
        assertTrue(order.getTickets().stream().allMatch(t->t.getStatus()==TicketStatus.CANCELLED));
        assertEquals(TicketStatus.AVAILABLE,tickets.findById(position.getId()).orElseThrow().getStatus());
        assertEquals(1,order.getTransDetails().size());assertEquals(PaymentStatus.FAILED,order.getTransDetails().get(0).getPaymentStatus());
        assertNull(order.getTickets().get(0).getQrCodeData());
    }

    @org.junit.jupiter.api.Test
    void missingBookingLinkParameterReturnsClientError() throws Exception {
        mvc.perform(get("/reservations/book").with(traveler()).with(traveler())).andExpect(status().isBadRequest());
        mvc.perform(get("/reservations/book").with(traveler()).with(traveler()).param("ticketId", "not-a-number"))
                .andExpect(status().isBadRequest());
    }

    @org.junit.jupiter.api.Test
    void restoredEarlierScheduleCannotIssueTicketsAfterDeparture() throws Exception {
        LocalDateTime baseline = LocalDateTime.now().minusMinutes(3);
        TripSeat first = seat(TransportType.AIR, "QA-RESET", baseline, "Reset A", "Reset B", "01");
        first.setScheduleChange(baseline.plusHours(1), "Chậm giờ");
        em.flush();
        MockHttpSession session = new MockHttpSession();
        String code = holdSingleSeat(first, session);
        // Model a restoration that took place before the original time passed.
        first.setScheduleChange(null, null);
        em.flush();
        em.clear();
        mvc.perform(get("/reservations/" + code).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.matchesPattern(
                        "(?s).*<button[^>]*id=\"simulatePayment\"[^>]*disabled[^>]*>.*")));
        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(flash().attributeExists("errorMessage"));
        Reservation held = reservations.findByBookingCode(code).orElseThrow();
        assertEquals(1,payments.findByReservationIdOrderByTransactionTimeDesc(held.getId()).size());
        assertEquals(PaymentStatus.FAILED,payments.findByReservationIdOrderByTransactionTimeDesc(held.getId()).get(0).getPaymentStatus());
        reservationService.releaseExpiredHoldReservations();
        em.flush();
        em.clear();
        assertEquals(ReservationStatus.CANCELLED, reservations.findByBookingCode(code).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(first.getId()).orElseThrow().getStatus());
    }

    @org.junit.jupiter.api.Test
    void exchangedOutboundKeepsItsLegWhenAirportDisplayNameDiffers() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(18).atTime(10, 0);
        TripSeat outbound = seat(TransportType.AIR, "QA-CODE-OUT", departure, "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", "01");
        TripSeat inbound = seat(TransportType.AIR, "QA-CODE-BACK", departure.plusDays(3), "Sài Gòn (SGN)", "Hà Nội (HAN)", "01");
        TripSeat replacement = seat(TransportType.AIR, "QA-CODE-NEW", departure.plusDays(1), "Nội Bài (HAN)", "Sài Gòn (SGN)", "01");
        var session = new MockHttpSession();
        String paymentStep = mvc.perform(postSingleSeat(outbound, session)
                        .param("returnTicketId", inbound.getId().toString()).param("returnDate", inbound.getDepartureTime().toLocalDate().toString())
                        .param("roundTrip", "true").param("passengers[0].returnSeatNumber", singleSeatChoice(inbound))
                        .with(req -> { req.setParameter("quotedTotal", singleSeatQuote(outbound).add(singleSeatQuote(inbound)).toPlainString()); return req; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = paymentStep.split("/")[2];
        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/reservations/" + code + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", outbound.getId().toString()).param("quotedAdjustment", "59500"))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        var order = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(2, order.getTickets().size());
        assertEquals(1L,em.createQuery("SELECT COUNT(p) FROM BookingPassenger p WHERE p.reservation=:order",Long.class).setParameter("order",order).getSingleResult());
        var exchanged = order.getTickets().stream().filter(ticket -> ticket.getSeat().getId().equals(replacement.getId()))
                .findFirst().orElseThrow();
        assertFalse(order.isReturnTicket(exchanged));
        assertEquals(replacement.getDepartureTime(), order.getEffectiveDepartureDate());
        assertEquals(inbound.getDepartureTime(), order.getEffectiveReturnDate());
        assertFalse(order.hasScheduleConflict());
        mvc.perform(get("/reservations/" + code).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đổi vé chiều đi")));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void failedSimulationCancelsAndImmediatelyReturnsBothLegs(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(12).atTime(9, 0);
        TripSeat outbound = seat(type, "FAIL-OUT", departure, "Demo A", "Demo B", "01");
        TripSeat inbound = seat(type, "FAIL-BACK", departure.plusDays(2), "Demo B", "Demo A", "02");
        MockHttpSession session = new MockHttpSession();
        String paymentStep = mvc.perform(postSingleSeat(outbound, session)
                        .param("roundTrip", "true")
                        .param("returnTicketId", inbound.getId().toString())
                        .param("returnDate", inbound.getDepartureTime().toLocalDate().toString())
                        .param("passengers[0].returnSeatNumber", singleSeatChoice(inbound))
                        .with(req -> { req.setParameter("quotedTotal", singleSeatQuote(outbound).add(singleSeatQuote(inbound)).toPlainString()); return req; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = paymentStep.split("/")[2];
        Reservation held = reservations.findByBookingCode(code).orElseThrow();
        BigDecimal amount = held.getTotalAmount();

        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "BANK_TRANSFER")
                        .param("amount", "1").param("simulateFailure", "true"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/reservations/" + code))
                .andExpect(flash().attribute("errorMessage", containsString("ghế đã được trả về kho")));
        em.flush();
        em.clear();

        Reservation cancelled = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus());
        assertEquals(2,cancelled.getTickets().size());
        assertTrue(cancelled.getTickets().stream().allMatch(t->t.getStatus()==TicketStatus.CANCELLED));
        for (Long id : java.util.List.of(outbound.getId(), inbound.getId())) {
            TripSeat returned = tickets.findById(id).orElseThrow();
            assertEquals(TicketStatus.AVAILABLE, returned.getStatus());
            assertNull(returned.getReservation());
            assertNull(returned.getTicketCode());
            assertNull(returned.getQrCodeData());
        }
        var attempts = payments.findByReservationIdOrderByTransactionTimeDesc(cancelled.getId());
        assertEquals(1, attempts.size());
        var failure = attempts.get(0);
        assertEquals(0, amount.compareTo(failure.getAmount()));
        assertEquals(PaymentMethod.BANK_TRANSFER, failure.getPaymentMethod());
        assertEquals(PaymentStatus.FAILED, failure.getPaymentStatus());
        mvc.perform(get("/my-bookings/transactions").with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(failure.getPaymentCode())))
                .andExpect(content().string(containsString("Đã thu 0 đ")))
                .andExpect(content().string(containsString("Số tiền yêu cầu")));

        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH").param("simulateFailure", "true"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/reservations/" + code));
        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(status().isSeeOther()).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(1, payments.findByReservationIdOrderByTransactionTimeDesc(cancelled.getId()).size());
        assertNotEquals(code, holdSingleSeat(outbound, session));
    }

    @org.junit.jupiter.api.Test
    void guestTicketLookupRequiresPhoneBeforeShowingQr() throws Exception {
        TripSeat available = seat(TransportType.TRAIN, "LOOKUP-QR", LocalDateTime.now().plusDays(6),
                "Test A", "Test B", "Toa 2 - Ghế 1");
        MockHttpSession booking = new MockHttpSession();
        String step = mvc.perform(postSingleSeat(available, booking))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = step.split("/")[2];
        var legacy=reservations.findByBookingCode(code).orElseThrow();
        legacy.setUser(null);legacy.setRequestKey(null);legacy.setRequestFingerprint(null); // Preserved V9 guest order fixture
        em.flush();
        mvc.perform(post("/payments/process").session(booking).with(anonymous()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(status().isSeeOther());
        MockHttpSession reader = new MockHttpSession();
        mvc.perform(get("/my-bookings/lookup").session(reader).param("code", code))
                .andExpect(status().isOk()).andExpect(content().string(containsString("value=\"" + code + "\"")));
        mvc.perform(get("/reservations/" + code).session(reader))
                .andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(post("/my-bookings/lookup").session(reader).with(csrf()).param("code", code).param("phone", "0902223333"))
                .andExpect(view().name("customer/guest_lookup")).andExpect(model().attributeExists("errorMessage"));
        mvc.perform(post("/my-bookings/lookup").session(reader).with(csrf()).param("code", code).param("phone", "0900000000"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/my-bookings/lookup/result/" + code));
        mvc.perform(get("/my-bookings/lookup/result/" + code).session(reader)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data:image/png;base64,")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("0900000000"))));
        mvc.perform(post("/my-bookings/lookup").session(reader).with(csrf()).param("code", code).param("phone", "0902223333"))
                .andExpect(view().name("customer/guest_lookup")).andExpect(model().attributeExists("errorMessage"));
        mvc.perform(get("/reservations/" + code).session(reader))
                .andExpect(status().isOk()).andExpect(content().string(containsString("data:image/png;base64,")));
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void changedPriceRequiresConfirmationBeforeEitherLegIsHeld(TransportType type) throws Exception {
        LocalDateTime departure = LocalDateTime.now().plusDays(10).withHour(9);
        TripSeat outbound = seat(type, "QUOTE-OUT", departure, "Test A", "Test B", "12A");
        TripSeat inbound = seat(type, "QUOTE-RET", departure.plusDays(2), "Test B", "Test A", "12B");
        if (type == TransportType.AIR) {
            outbound.setSeatClass("BUSINESS");
            inbound.setSeatClass("BUSINESS");
        }
        var before = roundTripAdultFare(outbound, false).add(roundTripAdultFare(inbound, false));
        long ordersBefore = reservations.count();
        inbound.setExtraFee(new BigDecimal("45000.25"));
        em.flush();
        var after = before.add(new BigDecimal("45000.25"));
        MockHttpSession session = new MockHttpSession();
        mvc.perform(roundTripQuote(outbound, inbound, session, before))
                .andExpect(status().isOk()).andExpect(view().name("reservation/booking_form"))
                .andExpect(model().attribute("fareChanged", true))
                .andExpect(content().string(containsString("Xác nhận giá mới và giữ chỗ")))
                .andExpect(content().string(containsString("45000.25")));
        em.flush();
        em.clear();
        assertEquals(ordersBefore, reservations.count());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(outbound.getId()).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(inbound.getId()).orElseThrow().getStatus());
        var confirmed = mvc.perform(roundTripQuote(outbound, inbound, session, after))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        assertEquals(0, after.compareTo(reservations.findByBookingCode(confirmed.split("/")[2]).orElseThrow().getTotalAmount()));
        mvc.perform(get(confirmed).session(session).with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(type == TransportType.AIR ? "1.275.000,25" : "1.015.000,25")));
        assertEquals(ordersBefore + 1, reservations.count());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder roundTripQuote(
            TripSeat outbound, TripSeat inbound, MockHttpSession session, BigDecimal amount) {
        return postSingleSeat(outbound, session)
                .param("roundTrip", "true").param("returnTicketId", inbound.getId().toString())
                .param("returnDate", inbound.getEffectiveDepartureTime().toLocalDate().toString())
                .param("passengers[0].returnSeatNumber", inbound.getSeatNumber())
                .with(request -> { request.setParameter("quotedTotal", amount.toPlainString()); return request; });
    }

    @org.junit.jupiter.api.Test
    void anonymousAndStaffCannotCreateCustomerBookings() throws Exception {
        TripSeat available = seat(TransportType.TRAIN, "V2-GUEST", LocalDateTime.now().plusDays(6),
                "Test A", "Test B", "Toa 2 - Ghế 1");
        long before = reservations.count();
        String travelDate = available.getDepartureTime().toLocalDate().toString();
        for (String role : new String[]{"ADMIN", "OPERATOR"}) {
            mvc.perform(get("/catalog").param("type", "TRAIN").param("departureDate", travelDate)
                            .with(user("staff").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Đặt vé bằng tài khoản Khách hàng hoặc Đại lý")))
                    .andExpect(content().string(containsString("Đổi tài khoản")))
                    .andExpect(content().string(containsString("aria-describedby=\"booking-account-required\"")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("href=\"/reservations/book?"))));
            mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", available.getId().toString())
                            .with(user("staff").roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(postSingleSeat(available, new MockHttpSession()).with(user("staff").roles(role)))
                    .andExpect(status().isForbidden());
        }
        assertEquals(before, reservations.count());
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departureDate", travelDate).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/reservations/book?")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Đổi tài khoản"))));
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departureDate", travelDate).with(traveler()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/reservations/book?")));
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", available.getId().toString()).with(anonymous()))
                .andExpect(status().isFound());
        mvc.perform(postSingleSeat(available, new MockHttpSession()).with(anonymous()))
                .andExpect(status().isFound());
        assertEquals(before, reservations.count());
    }

    @org.junit.jupiter.api.Test
    void legacyGuestOrderRetainsAutoSeatAndLookupAfterMigration() throws Exception {
        TripSeat seat = seat(TransportType.AIR, "V2-AIR", LocalDateTime.now().plusDays(6), "Test A", "Test B", "14D");
        seat.setExtraFee(BigDecimal.valueOf(50_000));
        em.flush();
        mvc.perform(get("/catalog").param("type", "AIR").param("departureDate", seat.getDepartureTime().toLocalDate().toString())
                        .param("departurePlace", seat.getDeparturePlace()).param("arrivalPlace", seat.getArrivalPlace()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("620.000")));
        MockHttpSession guest = new MockHttpSession();
        String paymentStep = mvc.perform(postSingleSeat(seat, guest, "0901234567", "AUTO")
                        .param("passengers[0].baggageKg", "20").with(req -> { req.setParameter("quotedTotal", "820000"); return req; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = paymentStep.split("/")[2];
        em.flush();
        em.clear();
        Reservation order = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        order.setUser(null); // Preserve guest access for historical orders
        order.setRequestKey(null);order.setRequestFingerprint(null); // Historical orders predate request identifiers.
        em.flush();
        assertNull(order.getUser());
        assertEquals(0, new BigDecimal("820000").compareTo(order.getTotalAmount()));
        var held = order.getTickets().get(0);
        assertEquals(TicketStatus.HELD, held.getStatus());
        assertEquals("14D", held.getSeatNumber());
        assertNull(held.getCustomerSeatNumber());
        assertEquals(20, held.getBaggageKg());
        order.setTotalAmount(new BigDecimal("820012.50")); // A legacy order may have an order-level difference without an itemized origin.
        em.flush();
        long heldOrders = reservations.count();
        mvc.perform(get(paymentStep).session(guest)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Phân chỗ khi check-in")))
                .andExpect(content().string(containsString("data-payment-price=\"baggage\">200.000 đ")))
                .andExpect(content().string(containsString("data-payment-price=\"recorded-difference\">12,5 đ")))
                .andExpect(content().string(containsString("id=\"payment-total-amount\">820.012,5")));
        mvc.perform(get(paymentStep).session(guest)).andExpect(status().isOk());
        assertEquals(heldOrders, reservations.count());
        MockHttpSession lookupSession = new MockHttpSession();
        String lookup = "/my-bookings/lookup/result/" + code;
        mvc.perform(post("/my-bookings/lookup").session(lookupSession).with(csrf()).param("phone", "0901234567").param("code", code))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(lookup));
        mvc.perform(get(lookup).session(lookupSession)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-lookup-status=\"CREATED\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data:image/png;base64,"))));
        mvc.perform(post("/payments/process").session(guest).with(csrf()).param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(status().isSeeOther());
        em.flush();
        em.clear();
        TripSeat issued = tickets.findById(seat.getId()).orElseThrow();
        assertEquals(TicketStatus.ISSUED, issued.getStatus());
        assertNull(issued.getCustomerSeatNumber());
        assertNotNull(issued.getQrCodeData());
    }

    @org.junit.jupiter.api.Test
    void soloEconomyRejectsManualChoiceAndAssignsAnAvailableSeatAtTheDisplayedFare() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(7).atTime(9, 0);
        TripSeat window = seat(TransportType.AIR, "SOLO-AIR", departure, "Solo A", "Solo B", "4A");
        window.setExtraFee(BigDecimal.valueOf(90000));
        TripSeat aisle = seat(TransportType.AIR, "SOLO-AIR", departure, "Solo A", "Solo B", "4C");
        TripSeat dearer = seat(TransportType.AIR, "SOLO-AIR", departure, "Solo A", "Solo B", "5C");
        dearer.setBasePrice(BigDecimal.valueOf(700000));
        em.flush();
        var session = new MockHttpSession();
        mvc.perform(postSingleSeat(window, session, "0901234567", window.getSeatNumber())
                        .param("tripId", window.getTrip().getId().toString()).param("seatClass", "ECONOMY"))
                .andExpect(model().attribute("errorMessage", containsString("phân ghế ngẫu nhiên")));
        var response = mvc.perform(postSingleSeat(window, session)
                        .param("tripId", window.getTrip().getId().toString()).param("seatClass", "ECONOMY"))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        var order = reservations.findByBookingCode(response.getRedirectedUrl().split("/")[2]).orElseThrow();
        var allocated = order.getTickets().get(0);
        assertTrue(java.util.Set.of(window.getId(), aisle.getId()).contains(allocated.getSeat().getId()));
        assertEquals(0, allocated.getExtraFee().signum());
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(620000)));
    }

    @org.junit.jupiter.api.Test
    void airCatalogFeaturesEconomyAndGroupsPayForTheirChosenSeatsWithinOneFare() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(8).atTime(10, 0);
        TripSeat window = seat(TransportType.AIR, "GROUP-AIR", departure, "Group A", "Group B", "5A");
        TripSeat aisle = seat(TransportType.AIR, "GROUP-AIR", departure, "Group A", "Group B", "5C");
        TripSeat business = seat(TransportType.AIR, "GROUP-AIR", departure, "Group A", "Group B", "2A");
        business.setSeatClass("BUSINESS");
        business.setBasePrice(BigDecimal.valueOf(450000));
        TripSeat first = seat(TransportType.AIR, "GROUP-AIR", departure, "Group A", "Group B", "1F");
        first.setSeatClass("FIRST");
        first.setBasePrice(BigDecimal.valueOf(700000));
        em.flush();
        mvc.perform(get("/catalog").param("type", "AIR").param("departureDate", departure.toLocalDate().toString())
                        .param("departurePlace", "Group A").param("arrivalPlace", "Group B").param("passengers", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Giá từ · Phổ thông")))
                .andExpect(content().string(containsString("data-price=\"620000")))
                .andExpect(content().string(containsString("610.000 đ")))
                .andExpect(content().string(containsString("860.000 đ")));
        var session = new MockHttpSession();
        mvc.perform(groupBooking(window, business.getSeatNumber(), session, "1280000"))
                .andExpect(model().attribute("errorMessage", containsString("kho của từng chặng")));
        mvc.perform(groupBooking(window, "AUTO", session, "1280000"))
                .andExpect(model().attribute("errorMessage", containsString("chọn vị trí cụ thể")));
        var response = mvc.perform(groupBooking(window, aisle.getSeatNumber(), session, "1280000"))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        Reservation order = reservations.findByBookingCode(response.getRedirectedUrl().split("/")[2]).orElseThrow();
        assertTrue(order.getTickets().stream().allMatch(ticket -> "ECONOMY".equals(ticket.getSeatClass())));
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(1280000)));
        assertEquals(0, order.getTickets().get(0).getExtraFee().compareTo(BigDecimal.valueOf(40000)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"BUSINESS", "FIRST"})
    void premiumSoloCanSelectWindowAndPaysItsSurcharge(String fareClass) throws Exception {
        TripSeat window = seat(TransportType.AIR, "PREMIUM-" + fareClass, LocalDateTime.now().plusDays(9),
                "Premium A", "Premium B", "1F");
        window.setSeatClass(fareClass);
        em.flush();
        var session = new MockHttpSession();
        mvc.perform(postSingleSeat(window, session, "0901234567", "AUTO"))
                .andExpect(model().attribute("errorMessage", containsString("chọn vị trí cụ thể")));
        String code = holdSingleSeat(window, session);
        var ticket = reservations.findByBookingCode(code).orElseThrow().getTickets().get(0);
        assertEquals("1F", ticket.getCustomerSeatNumber());
        assertEquals(0, ticket.getFinalPrice().compareTo(BigDecimal.valueOf(660000)));
    }

    @org.junit.jupiter.api.Test
    void trainCatalogFeaturesHardSeatAndGroupBuysDifferentTiersWithinOneBerthClass() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(8).atTime(10, 0);
        TripSeat hard = seat(TransportType.TRAIN, "TRAIN-CLASSES", departure, "Ga A", "Ga B", "Toa 1 - Ghế 1");
        hard.setSeatClass("HARD_SEAT");
        hard.setBasePrice(BigDecimal.valueOf(450000));
        TripSeat soft = seat(TransportType.TRAIN, "TRAIN-CLASSES", departure, "Ga A", "Ga B", "Toa 2 - Ghế 1");
        soft.setBasePrice(BigDecimal.valueOf(400000));
        TripSeat lower = seat(TransportType.TRAIN, "TRAIN-CLASSES", departure, "Ga A", "Ga B", "Toa 3 - Giường 1");
        lower.setSeatClass("SLEEPER_6");
        lower.setBasePrice(BigDecimal.valueOf(950000));
        TripSeat middle = seat(TransportType.TRAIN, "TRAIN-CLASSES", departure, "Ga A", "Ga B", "Toa 3 - Giường 3");
        middle.setSeatClass("SLEEPER_6");
        middle.setBasePrice(BigDecimal.valueOf(880000));
        TripSeat upper = seat(TransportType.TRAIN, "TRAIN-CLASSES", departure, "Ga A", "Ga B", "Toa 3 - Giường 5");
        upper.setSeatClass("SLEEPER_6");
        upper.setBasePrice(BigDecimal.valueOf(800000));
        TripSeat sleeper4 = seat(TransportType.TRAIN, "TRAIN-CLASSES", departure, "Ga A", "Ga B", "Toa 4 - Giường 3");
        sleeper4.setSeatClass("SLEEPER_4");
        sleeper4.setBasePrice(BigDecimal.valueOf(1150000));
        em.flush();
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departureDate", departure.toLocalDate().toString())
                        .param("departurePlace", "Ga A").param("arrivalPlace", "Ga B").param("passengers", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Giá từ · Ghế cứng")))
                .andExpect(content().string(containsString("data-price=\"460000")))
                .andExpect(content().string(containsString("data-fare-class=\"SOFT_SEAT\"")))
                .andExpect(content().string(containsString("data-fare-class=\"SLEEPER_6\"")))
                .andExpect(content().string(containsString("data-fare-class=\"SLEEPER_4\"")))
                .andExpect(content().string(containsString("data-fare-tier=\"3\"")))
                .andExpect(content().string(containsString("960.000 đ")))
                .andExpect(content().string(containsString("890.000 đ")))
                .andExpect(content().string(containsString("810.000 đ")))
                .andExpect(content().string(containsString("1.160.000 đ")));
        mvc.perform(get("/reservations/book").with(traveler()).param("tripId", lower.getTrip().getId().toString())
                        .param("seatClass", lower.getSeatClass()).param("passengers", "2"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("data-berth-tier=\"3\"")));
        MockHttpSession session = new MockHttpSession();
        mvc.perform(groupBooking(lower, sleeper4.getSeatNumber(), session, "1770000"))
                .andExpect(model().attribute("errorMessage", containsString("kho của từng chặng")));
        var result = mvc.perform(groupBooking(lower, upper.getSeatNumber(), session, "1770000"))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        Reservation order = reservations.findByBookingCode(result.getRedirectedUrl().split("/")[2]).orElseThrow();
        assertEquals(java.util.List.of("SLEEPER_6", "SLEEPER_6"), order.getTickets().stream().map(Ticket::getSeatClass).toList());
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(1770000)));
        mvc.perform(get(result.getRedirectedUrl()).session(session).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("1.770.000")));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder groupBooking(
            TripSeat firstSeat, String secondSeatNumber, MockHttpSession session, String total) {
        return postSingleSeat(firstSeat, session, "0901234567", firstSeat.getSeatNumber())
                .param("tripId", firstSeat.getTrip().getId().toString()).param("seatClass", firstSeat.getSeatClass())
                .param("passengers[1].fullName", "Khach Hai").param("passengers[1].title", "MALE")
                .param("passengers[1].birthDate", "1991-01-01").param("passengers[1].idCard", "001200004321")
                .param("passengers[1].passengerType", "ADULT").param("passengers[1].seatNumber", secondSeatNumber)
                .with(req -> { req.setParameter("quotedTotal", total); return req; });
    }

    @org.junit.jupiter.api.Test
    void trainCannotAutoAssignOrCreateAHoldForInvalidAge() throws Exception {
        LocalDateTime departure = LocalDateTime.now().plusDays(6);
        TripSeat available = seat(TransportType.TRAIN, "V2-TRAIN", departure, "Test A", "Test B", "Toa 2 - Ghế 1");
        long before = reservations.count();
        mvc.perform(postSingleSeat(available, new MockHttpSession(), "0901234567", "AUTO"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("errorMessage"));
        mvc.perform(postSingleSeat(available, new MockHttpSession(), "0901234567")
                        .param("passengers[0].baggageKg", "50"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("errorMessage"));
        mvc.perform(postSingleSeat(available, new MockHttpSession(), "0901234567").with(request -> {
                    request.setParameter("passengers[0].birthDate", departure.toLocalDate().minusYears(8).toString());
                    return request;
                })).andExpect(status().isOk()).andExpect(model().attributeExists("errorMessage"));
        mvc.perform(postSingleSeat(available, new MockHttpSession()).with(request -> {
                    request.removeParameter("passengers[0].title");
                    return request;
                })).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("bookingRequest", "passengers[0].title"));
        em.flush();
        em.clear();
        assertEquals(before, reservations.count());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(available.getId()).orElseThrow().getStatus());
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void soloChildrenAndInfantsCannotHoldATicket(TransportType type) throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(6).atTime(10, 0);
        TripSeat seat = seat(type, "SOLO-AGE", departure, "Age A", "Age B", "12A");
        boolean air = type == TransportType.AIR;
        long ordersBefore = reservations.count();
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", seat.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(air ? "Trẻ em (từ 2 đến dưới 12 tuổi)" : "Trẻ em (từ 6 đến dưới 10 tuổi)")))
                .andExpect(content().string(containsString(air ? "Em bé (từ 7 ngày đến dưới 2 tuổi)" : "Trẻ nhỏ (dưới 6 tuổi)")))
                .andExpect(content().string(containsString("Đơn một hành khách chỉ áp dụng cho người đi từ đủ " + (air ? 14 : 10) + " tuổi.")));
        for (PassengerType passengerType : java.util.List.of(PassengerType.CHILD, PassengerType.INFANT)) {
            int age = passengerType == PassengerType.CHILD ? 8 : 1;
            mvc.perform(postSingleSeat(seat, new MockHttpSession()).with(request -> {
                        request.setParameter("passengers[0].birthDate", departure.toLocalDate().minusYears(age).toString());
                        request.setParameter("passengers[0].passengerType", passengerType.name());
                        return request;
                    }))
                    .andExpect(status().isOk()).andExpect(model().attribute("errorMessage", containsString("Đơn một hành khách")));
        }
        assertEquals(ordersBefore, reservations.count());
        assertEquals(TicketStatus.AVAILABLE, seat.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"only-letters", "12345678", "1234567890123456", "0900+000000", "09--00-00-00-00", "1234567890", "+84 912-345-678"})
    void invalidBookingPhoneLeavesSeatAvailable(String phone) throws Exception {
        TripSeat available = seat(TransportType.AIR, "TEST-PHONE", LocalDateTime.now().plusDays(5), "Test A", "Test B", "01");
        long ordersBefore = reservations.count();
        mvc.perform(postSingleSeat(available, new MockHttpSession(), phone))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("bookingRequest", "customerPhone"));
        em.flush();
        em.clear();
        assertEquals(ordersBefore, reservations.count());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(available.getId()).orElseThrow().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0912345678", "0281234567"})
    void acceptsDomesticBookingPhone(String phone) throws Exception {
        TripSeat available = seat(TransportType.TRAIN, "TEST-PHONE", LocalDateTime.now().plusDays(5), "Test A", "Test B", "01");
        var response = mvc.perform(postSingleSeat(available, new MockHttpSession(), phone))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        assertEquals(phone, reservations.findByBookingCode(response.getRedirectedUrl().split("/")[2])
                .orElseThrow().getCustomerPhone());
    }

    private String holdSingleSeat(TripSeat seat, MockHttpSession session) throws Exception {
        var response = mvc.perform(postSingleSeat(seat, session))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        return response.getRedirectedUrl().split("/")[2];
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postSingleSeat(TripSeat seat, MockHttpSession guest) {
        return postSingleSeat(seat, guest, "0900000000");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postSingleSeat(TripSeat seat, MockHttpSession guest, String phone) {
        return postSingleSeat(seat, guest, phone, singleSeatChoice(seat));
    }

    private String singleSeatChoice(TripSeat seat) {
        return seat.getTransportType() == TransportType.AIR && "ECONOMY".equals(seat.getSeatClass())
                ? BookingFare.AUTO_SEAT : seat.getSeatNumber();
    }

    private BigDecimal singleSeatQuote(TripSeat seat) {
        return roundTripAdultFare(seat, BookingFare.AUTO_SEAT.equals(singleSeatChoice(seat)));
    }

    private BigDecimal roundTripAdultFare(TripSeat seat, boolean automatic) {
        return BookingFare.quote(seat, PassengerType.ADULT, automatic, 0,
                strategies.getStrategy(seat.getTransportType())).withDiscount(5).total();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postSingleSeat(TripSeat seat, MockHttpSession guest, String phone, String number) {
        return post("/reservations/book").param("requestKey",java.util.UUID.randomUUID().toString()).session(guest).with(traveler()).with(csrf())
                        .param("ticketId", seat.getId().toString()).param("transportType", seat.getTransportType().name())
                        .param("departurePlace", seat.getDeparturePlace()).param("arrivalPlace", seat.getArrivalPlace())
                        .param("vehicleCode", seat.getVehicleCode()).param("departureDate", seat.getDepartureTime().toLocalDate().toString())
                        .param("customerName", "Demo").param("customerPhone", phone)
                        .param("customerEmail", "demo@example.invalid").param("passengers[0].fullName", "Demo")
                        .param("passengers[0].title", "MALE").param("passengers[0].birthDate", "1990-01-01")
                        .param("passengers[0].idCard", "001200001234").param("passengers[0].passengerType", "ADULT")
                        .param("passengers[0].seatNumber", number)
                        .param("quotedTotal", quote(seat, BookingFare.AUTO_SEAT.equals(number), 0).toPlainString());
    }

    private BigDecimal quote(TripSeat seat, boolean automatic, int baggageKg) {
        return BookingFare.quote(seat, PassengerType.ADULT, automatic, baggageKg,
                strategies.getStrategy(seat.getTransportType())).total();
    }

}
