package com.dulich.ticketmanagement.controller;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
        TripSeat out = seat(type, "TEST-OUT", time, "Test A", "Test B", "01");
        seat(type, "TEST-OUT", time, "Test A", "Test B", "02");
        TripSeat otherClass = seat(type, "TEST-OUT", time, "Test A", "Test B", "11");
        otherClass.setSeatClass(type == TransportType.AIR ? "BUSINESS" : "SLEEPER_4");
        TripSeat back = seat(type, "TEST-BACK", date.atTime(17, 0), "Test B", "Test A", "03");
        TripSeat backSecond = seat(type, "TEST-BACK", date.atTime(17, 0), "Test B", "Test A", "04");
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
                .param("quotedTotal", type == TransportType.AIR ? "2230000" : "1790000");
        for (int i = 0; i < 2; i++) {
            String key = "passengers[" + i + "].";
            posted.param(key + "fullName", i == 0 ? "Demo Mot" : "Demo Hai").param(key + "idCard","001200001234")
                    .param(key + "title", "MALE").param(key + "birthDate", time.toLocalDate().minusYears(i == 0 ? 30 : 8).toString())
                    .param(key + "passengerType", i == 0 ? "ADULT" : "CHILD")
                    .param(key + "seatNumber",i == 0 ? "01" : "02").param(key + "returnSeatNumber",i == 0 ? "03" : "04");
        }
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
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(type == TransportType.AIR ? 2230000 : 1790000)));
        var reviewResult = mvc.perform(get(paymentStep).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-countdown-target=")))
                .andExpect(content().string(containsString("Xác nhận và thanh toán")))
                .andExpect(content().string(containsString("id=\"payment-outbound\"")))
                .andExpect(content().string(containsString("id=\"payment-inbound\"")))
                .andExpect(content().string(containsString("data-payment-price=\"service\"")))
                .andExpect(content().string(containsString("simulatePayment"))).andReturn();
        var review = (com.dulich.ticketmanagement.service.PaymentReview) reviewResult.getModelAndView().getModel().get("paymentReview");
        assertEquals(java.util.List.of("01", "02"), review.legs().get(0).tickets().stream()
                .map(row -> row.ticket().getCustomerSeatLabel()).toList());
        assertEquals(java.util.List.of("03", "04"), review.legs().get(1).tickets().stream()
                .map(row -> row.ticket().getCustomerSeatLabel()).toList());
        assertNotEquals(review.legs().get(0).tickets().get(0).fareLabel(), review.legs().get(1).tickets().get(0).fareLabel());
        assertEquals(0, order.getTotalAmount().compareTo(review.base().add(review.service()).add(review.seat()).add(review.baggage())));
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
        for (var t : issued) {
            assertEquals(TicketStatus.ISSUED,t.getStatus());
            assertTrue(codes.add(t.getTicketCode()));
            assertTrue(t.getQrCodeData().startsWith("data:image/"));
        }
        mvc.perform(get(detail).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"issued-outbound\"")))
                .andExpect(content().string(containsString("id=\"issued-inbound\"")))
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
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-booking-action=\"cancel\""))));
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
        var preview = mvc.perform(get(detail + "/cancel").session(guest).with(traveler()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Điều kiện hủy")))
                .andExpect(content().string(containsString("Hủy cả hai chiều")))
                .andExpect(content().string(containsString("Số tiền hoàn mô phỏng"))).andReturn();
        var quote = (com.dulich.ticketmanagement.service.CancellationQuote) preview.getModelAndView().getModel().get("quote");
        assertEquals(10, quote.charge().percent());
        assertEquals(0, order.getTotalAmount().compareTo(quote.fee().add(quote.refund())));
        revisedOutbound.setScheduleChange(LocalDateTime.now().plusHours(2), "Cập nhật giờ khởi hành");
        em.flush();
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf()).param("quoteVersion", quote.reviewVersion()))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail + "/cancel"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(ReservationStatus.CONFIRMED, reservations.findByBookingCode(code).orElseThrow().getStatus());
        assertEquals(TicketStatus.ISSUED, tickets.findById(out.getId()).orElseThrow().getStatus());
        revisedOutbound.setScheduleChange(null, null);
        em.flush();
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf()).param("quoteVersion", quote.reviewVersion()))
                    .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail));
        }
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
        assertEquals(1, refunds.size());
        var refund = refunds.get(0);
        assertEquals(0, quote.refund().compareTo(refund.getAmount()));
        assertTrue(refund.getPaymentCode().startsWith("DEMO-REFUND-"));
        assertEquals(PaymentMethod.VNPAY, refund.getPaymentMethod());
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

        var quote = reservationService.quoteCancellation(issued);
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf()).param("quoteVersion", quote.reviewVersion()))
                .andExpect(redirectedUrl(detail));
        em.flush();
        em.clear();
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(seat.getId()).orElseThrow().getStatus());
        var refund = payments.findByReservationIdOrderByTransactionTimeDesc(issued.getId()).stream()
                .filter(transaction -> transaction.getPaymentStatus() == PaymentStatus.REFUNDED)
                .findFirst().orElseThrow();
        assertEquals(PaymentMethod.BANK_TRANSFER, refund.getPaymentMethod());
        assertTrue(refund.getPaymentCode().startsWith("DEMO-REFUND-"));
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
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(second.getId()).orElseThrow().getStatus());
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
                        .param("roundTrip", "true").param("passengers[0].returnSeatNumber", inbound.getSeatNumber())
                        .with(req -> { req.setParameter("quotedTotal", quote(outbound, false, 0).add(quote(inbound, false, 0)).toPlainString()); return req; }))
                .andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        String code = paymentStep.split("/")[2];
        mvc.perform(post("/payments/process").with(traveler()).with(csrf())
                        .param("bookingCode", code).param("paymentMethod", "CASH"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/reservations/" + code + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", outbound.getId().toString()).param("quotedAdjustment", "62000"))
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
                        .param("passengers[0].returnSeatNumber", inbound.getSeatNumber())
                        .with(req -> { req.setParameter("quotedTotal", quote(outbound, false, 0).add(quote(inbound, false, 0)).toPlainString()); return req; }))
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
        var before = quote(outbound, false, 0).add(quote(inbound, false, 0));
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
                .andExpect(content().string(containsString(type == TransportType.AIR ? "1.285.000,25" : "1.065.000,25")));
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
        return postSingleSeat(seat, guest, phone, seat.getSeatNumber());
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
