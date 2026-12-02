package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.repository.UserRepository;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.EmailService;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {"app.demo-data.enabled=false", "spring.jpa.hibernate.ddl-auto=none"})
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
    @Autowired TicketRepository tickets;
    @Autowired ReservationRepository reservations;
    @Autowired TransDetailRepository payments;
    @Autowired EntityManager em;
    @Autowired com.dulich.ticketmanagement.service.ReservationService reservationService;
    @MockBean EmailService email;
    @MockBean TaskScheduler scheduler;

    private Ticket seat(TransportType type, String code, LocalDateTime time, String from, String to, String number) {
        Ticket t = new Ticket();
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
        t.setPassengerType(PassengerType.ADULT);
        t.setBasePrice(new BigDecimal("500000"));
        t.setServiceFee(BigDecimal.valueOf(type == TransportType.AIR ? 120000 : 10000));
        t.setFinalPrice(t.getBasePrice().add(t.getServiceFee()));
        t.setStatus(TicketStatus.AVAILABLE);
        return tickets.saveAndFlush(t);
    }

    @org.junit.jupiter.api.Test
    void showsOvernightArrivalAndUsesCheckoutPricesForBothLegs() throws Exception {
        LocalDate day = LocalDate.now().plusDays(20);
        Ticket out = seat(TransportType.TRAIN, "PRICE-OUT", day.atTime(8, 0), "Ga Hà Nội", "Ga Đà Nẵng", "01");
        out.setArrivalTime(day.plusDays(1).atStartOfDay());
        Ticket back = seat(TransportType.TRAIN, "PRICE-BACK", day.plusDays(3).atTime(15, 30), "Ga Đà Nẵng", "Ga Hà Nội", "01");
        // Legacy stored totals and admin-entered fees can differ from the passenger pricing rule.
        for (Ticket ticket : java.util.List.of(out, back)) {
            ticket.setServiceFee(BigDecimal.ZERO);
            ticket.setExtraFee(BigDecimal.valueOf(15000));
            ticket.setFinalPrice(BigDecimal.valueOf(500000));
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
        mvc.perform(get("/reservations/return").with(traveler()).param("ticketId", out.getId().toString())
                        .param("returnDate", back.getDepartureTime().toLocalDate().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("525.000 đ / người lớn")));
    }

    @ParameterizedTest
    @EnumSource(value = TicketStatus.class, names = {"HELD", "ISSUED"})
    void catalogReturnListAndSeatMapAgreeOnLegacyDuplicates(TicketStatus occupied) throws Exception {
        LocalDateTime time = LocalDate.now().plusDays(18).atTime(9, 0);
        Ticket out = seat(TransportType.AIR, "DUP-OUT", time.minusDays(2), "Dup A", "Dup B", "12A");
        Ticket stale = seat(TransportType.AIR, "DUP-BACK", time, "Dup B", "Dup A", "12A");
        Ticket busy = seat(TransportType.AIR, "DUP-BACK", time, "Dup B", "Dup A", " 12a");
        busy.setStatus(occupied);
        Ticket free = seat(TransportType.AIR, "DUP-BACK", time, "Dup B", "Dup A", "12B");
        seat(TransportType.AIR, "DUP-BACK", time, "Dup B", "Dup A", "12b");
        em.flush();
        var rows = tickets.searchAvailableTickets(TransportType.AIR, "Dup B", null, "Dup A", null, time, time);
        assertEquals(java.util.List.of(free.getId()), rows.stream().map(Ticket::getId).toList());
        assertEquals(2, tickets.findByVehicleAndDepartureTime("DUP-BACK", time).size());
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", stale.getId().toString()).param("passengers", "2"))
                .andExpect(status().isOk()).andExpect(model().attribute("enoughSeats", false));
        mvc.perform(get("/reservations/return").with(traveler()).param("ticketId", out.getId().toString())
                        .param("returnDate", time.toLocalDate().toString()).param("passengers", "2"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.empty()));
        assertTrue(tickets.findAvailableSeats(null).stream().noneMatch(t -> t.getId().equals(stale.getId())));
        busy.setStatus(TicketStatus.AVAILABLE);
        em.flush();
        assertEquals(2, tickets.searchAvailableTickets(TransportType.AIR, "Dup B", null, "Dup A", null, time, time).size());
    }

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void bookPayLookupAndCancelBothLegs(TransportType type) throws Exception {
        LocalDateTime time = LocalDate.now().plusDays(14).atTime(9, 0);
        LocalDate date = time.plusDays(2).toLocalDate();
        Ticket out = seat(type, "TEST-OUT", time, "Test A", "Test B", "01");
        seat(type, "TEST-OUT", time, "Test A", "Test B", "02");
        Ticket back = seat(type, "TEST-BACK", date.atTime(17, 0), "Test B", "Test A", "03");
        seat(type, "TEST-BACK", date.atTime(17, 0), "Test B", "Test A", "04");
        MockHttpSession guest = new MockHttpSession();
        mvc.perform(get("/catalog").param("type", type.name()).param("roundTrip","true")
                .param("departurePlace","Test A").param("arrivalPlace","Test B").param("returnDate", date.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("/reservations/return?")));
        mvc.perform(get("/reservations/return").with(traveler()).param("ticketId", out.getId().toString())
                .param("returnDate", date.toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("returnTicketId=" + back.getId())));
        String form = mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", out.getId().toString())
                .param("returnTicketId", back.getId().toString()).param("returnDate",date.toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("passengers[1].returnSeatNumber")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var json = java.util.regex.Pattern.compile("<script[^>]*id=\"seatPrices\"[^>]*>(.*?)</script>", java.util.regex.Pattern.DOTALL).matcher(form);
        assertTrue(json.find());
        var quotes = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json.group(1));
        assertEquals(type == TransportType.AIR ? 620000 : 510000, quotes.get(out.getId().toString()).get("ADULT").intValue());
        mvc.perform(get("/reservations/return").with(traveler()).param("ticketId", out.getId().toString())
                .param("returnDate",date.minusDays(1).toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/reservations/return").with(traveler()).param("ticketId", out.getId().toString())
                .param("returnDate",date.toString()).param("passengers","3"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.empty()));
        var posted = post("/reservations/book").session(guest).with(traveler()).with(csrf())
                .param("ticketId", out.getId().toString()).param("returnTicketId",back.getId().toString())
                .param("roundTrip","true").param("returnDate",date.toString()).param("transportType",type.name())
                .param("departurePlace","Test A").param("arrivalPlace","Test B").param("vehicleCode","TEST-OUT")
                .param("departureDate",time.toLocalDate().toString()).param("customerName","Demo")
                .param("customerPhone","0900000000").param("customerEmail","demo@example.invalid");
        for (int i = 0; i < 2; i++) {
            String key = "passengers[" + i + "].";
            posted.param(key + "fullName","Demo " + i).param(key + "idCard","001200001234")
                    .param(key + "passengerType", i == 0 ? "ADULT" : "CHILD")
                    .param(key + "seatNumber",i == 0 ? "01" : "02").param(key + "returnSeatNumber",i == 0 ? "03" : "04");
        }
        String paymentStep = mvc.perform(posted).andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        assertTrue(paymentStep.endsWith("/payment-step"));
        String detail = paymentStep.substring(0, paymentStep.lastIndexOf('/'));
        em.flush();
        em.clear();
        String code = detail.substring(detail.lastIndexOf('/') + 1);
        Reservation order = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(4, order.getTickets().size());
        assertEquals(2, order.getPassengerCount());
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(type == TransportType.AIR ? 2230000 : 1790000)));
        mvc.perform(get(paymentStep).session(guest).with(traveler())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-countdown-target=")))
                .andExpect(content().string(containsString("simulatePayment")));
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
        var codes = new HashSet<String>();
        for (Ticket t : issued) {
            assertEquals(TicketStatus.ISSUED,t.getStatus());
            assertTrue(codes.add(t.getTicketCode()));
            assertTrue(t.getQrCodeData().startsWith("data:image/"));
        }
        var other = new MockHttpSession();
        mvc.perform(post("/my-bookings/lookup").session(other).with(csrf()).param("phone","0900000000"))
                .andExpect(view().name("customer/guest_lookup")).andExpect(model().attributeDoesNotExist("foundReservations"));
        mvc.perform(post("/my-bookings/lookup").session(other).with(csrf()).param("phone","0900000000").param("code",code))
                .andExpect(view().name("customer/guest_lookup"));
        mvc.perform(post(detail + "/cancel").session(other).with(csrf()).param("phone", "0900000000"))
                .andExpect(redirectedUrl("/my-bookings/lookup?code=" + code));
        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf())).andExpect(redirectedUrl(detail));
        em.flush();
        em.clear();
        for (Ticket ticket : issued) {
            Ticket free = tickets.findById(ticket.getId()).orElseThrow();
            assertEquals(TicketStatus.AVAILABLE, free.getStatus());
            assertNull(free.getReservation());
        }
        var refund = payments.findByReservationIdOrderByTransactionTimeDesc(order.getId()).stream()
                .filter(transaction -> transaction.getPaymentStatus() == PaymentStatus.REFUNDED).findFirst().orElseThrow();
        assertTrue(refund.getPaymentCode().startsWith("DEMO-REFUND-"));
        assertEquals(PaymentMethod.VNPAY, refund.getPaymentMethod());
    }

    @org.junit.jupiter.api.Test
    void simulationDoesNotIssueTicketsAfterTheHoldExpires() throws Exception {
        LocalDateTime time = LocalDate.now().plusDays(20).atTime(9, 0);
        Ticket seat = seat(TransportType.AIR, "DECLINE-FLT", time, "Decline A", "Decline B", "12A");
        MockHttpSession guest = new MockHttpSession();
        String bookingCode = holdSingleSeat(seat, guest);
        em.flush();
        em.clear();
        Reservation held = reservations.findByBookingCode(bookingCode).orElseThrow();
        held.setHoldExpiresAt(LocalDateTime.now().minusMinutes(1));
        em.flush();
        mvc.perform(post("/payments/process").session(guest).with(traveler()).with(csrf())
                        .param("bookingCode", bookingCode).param("paymentMethod", "VNPAY"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(ReservationStatus.CREATED, reservations.findByBookingCode(bookingCode).orElseThrow().getStatus());
        assertEquals(TicketStatus.HELD, tickets.findById(seat.getId()).orElseThrow().getStatus());
        assertTrue(payments.findByReservationIdOrderByTransactionTimeDesc(held.getId()).isEmpty());
    }

    @org.junit.jupiter.api.Test
    void simulatedCheckoutIssuesOneQrTicketAndRecordsOnePaymentOnRetry() throws Exception {
        Ticket seat = seat(TransportType.TRAIN, "LOCAL-DEMO", LocalDate.now().plusDays(20).atTime(8, 0),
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
        Ticket issuedSeat = issued.getTickets().get(0);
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

        mvc.perform(post(detail + "/cancel").session(guest).with(traveler()).with(csrf())).andExpect(redirectedUrl(detail));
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
        Ticket original = seat(type, "OPS-1", departure, "Ops A", "Ops B", "01");
        Ticket neighboringSeat = seat(type, "OPS-1", departure, "Ops A", "Ops B", "02");
        Ticket replacement = seat(type, "OPS-2", departure.plusDays(1), "Ops A", "Ops B", "01");
        mvc.perform(get("/reservations/book").param("ticketId", original.getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/login")));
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
        mvc.perform(get(detail + "/exchange").with(traveler()).param("replacementId", replacement.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Xác nhận đổi vé")));
        String amount = type == TransportType.AIR ? "62000" : "25500";
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", "1"))
                .andExpect(flash().attributeExists("errorMessage"));
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", amount))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(detail))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();
        Ticket freed = tickets.findById(original.getId()).orElseThrow();
        Ticket issued = tickets.findById(replacement.getId()).orElseThrow();
        assertEquals(TicketStatus.AVAILABLE, freed.getStatus());
        assertNull(freed.getQrCodeData());
        assertNull(freed.getReservation());
        assertEquals(TicketStatus.ISSUED, issued.getStatus());
        assertNotEquals(oldQr, issued.getQrCodeData());
        assertEquals(code, issued.getReservation().getBookingCode());
        assertEquals(2, payments.findByReservationIdOrderByTransactionTimeDesc(issued.getReservation().getId()).size());
        mvc.perform(post(detail + "/exchange").with(traveler()).with(csrf())
                        .param("returning", "false").param("replacementId", replacement.getId().toString())
                        .param("previousSeatId", original.getId().toString()).param("quotedAdjustment", amount))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @org.junit.jupiter.api.Test
    void updatedAirRulesChangeFareAndEnforceLimitAcrossSeats() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(10).atTime(7, 0);
        Ticket first = seat(TransportType.AIR, "QUOTA-FLT", departure, "Limit A", "Limit B", "01");
        Ticket second = seat(TransportType.AIR, "QUOTA-FLT", departure, "Limit A", "Limit B", "02");
        mvc.perform(post("/admin/tickets/rules").with(user("operator").roles("OPERATOR")).with(csrf())
                        .param("type", "AIR").param("serviceFee", "70000").param("early", "10")
                        .param("standard", "30").param("exchange", "12")
                        .param("advanceHours", "48").param("advanceSeats", "1"))
                .andExpect(redirectedUrl("/admin/tickets/rules?type=AIR")).andExpect(flash().attributeExists("successMessage"));
        MockHttpSession session = new MockHttpSession();
        String code = holdSingleSeat(first, session);
        assertEquals(0, new BigDecimal("570000").compareTo(reservations.findByBookingCode(code).orElseThrow().getTotalAmount()));
        mvc.perform(postSingleSeat(second, session))
                .andExpect(view().name("reservation/booking_form"))
                .andExpect(model().attribute("errorMessage", containsString("đợt mở bán sớm")));
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(second.getId()).orElseThrow().getStatus());
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", second.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attribute("enoughSeats", false));
        mvc.perform(get("/catalog").param("type", "AIR").param("departureDate", departure.toLocalDate().toString())
                        .param("departurePlace", "Limit A").param("arrivalPlace", "Limit B"))
                .andExpect(status().isOk()).andExpect(model().attribute("tickets", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/policies")).andExpect(status().isOk())
                .andExpect(content().string(containsString("70.000 đ/khách")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Cố định 120.000"))));
    }

    @org.junit.jupiter.api.Test
    void trainTooCloseToDepartureIsNotOffered() throws Exception {
        LocalDateTime departure = LocalDateTime.now().plusMinutes(20);
        Ticket train = seat(TransportType.TRAIN, "QA-LATE-TRAIN", departure, "Late A", "Late B", "01");
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", train.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attribute("enoughSeats", false));
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departureDate", departure.toLocalDate().toString())
                        .param("departurePlace", "Late A").param("arrivalPlace", "Late B"))
                .andExpect(status().isOk()).andExpect(model().attribute("tickets", org.hamcrest.Matchers.empty()));
    }

    @org.junit.jupiter.api.Test
    void missingBookingLinkParameterReturnsClientError() throws Exception {
        mvc.perform(get("/reservations/book").with(traveler())).andExpect(status().isBadRequest());
        mvc.perform(get("/reservations/book").with(traveler()).param("ticketId", "not-a-number"))
                .andExpect(status().isBadRequest());
    }

    @org.junit.jupiter.api.Test
    void restoredEarlierScheduleCannotIssueTicketsAfterDeparture() throws Exception {
        LocalDateTime baseline = LocalDateTime.now().minusMinutes(3);
        Ticket first = seat(TransportType.AIR, "QA-RESET", baseline, "Reset A", "Reset B", "01");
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
        assertTrue(payments.findByReservationIdOrderByTransactionTimeDesc(held.getId()).isEmpty());
        reservationService.releaseExpiredHoldReservations();
        em.flush();
        em.clear();
        assertEquals(ReservationStatus.CANCELLED, reservations.findByBookingCode(code).orElseThrow().getStatus());
        assertEquals(TicketStatus.AVAILABLE, tickets.findById(first.getId()).orElseThrow().getStatus());
    }

    @org.junit.jupiter.api.Test
    void exchangedOutboundKeepsItsLegWhenAirportDisplayNameDiffers() throws Exception {
        LocalDateTime departure = LocalDate.now().plusDays(18).atTime(10, 0);
        Ticket outbound = seat(TransportType.AIR, "QA-CODE-OUT", departure, "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", "01");
        Ticket inbound = seat(TransportType.AIR, "QA-CODE-BACK", departure.plusDays(3), "Sài Gòn (SGN)", "Hà Nội (HAN)", "01");
        Ticket replacement = seat(TransportType.AIR, "QA-CODE-NEW", departure.plusDays(1), "Nội Bài (HAN)", "Sài Gòn (SGN)", "01");
        var session = new MockHttpSession();
        String paymentStep = mvc.perform(postSingleSeat(outbound, session)
                        .param("returnTicketId", inbound.getId().toString()).param("returnDate", inbound.getDepartureTime().toLocalDate().toString())
                        .param("roundTrip", "true").param("passengers[0].returnSeatNumber", inbound.getSeatNumber()))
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
        Ticket exchanged = order.getTickets().stream().filter(ticket -> ticket.getId().equals(replacement.getId()))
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
        Ticket outbound = seat(type, "FAIL-OUT", departure, "Demo A", "Demo B", "01");
        Ticket inbound = seat(type, "FAIL-BACK", departure.plusDays(2), "Demo B", "Demo A", "02");
        MockHttpSession session = new MockHttpSession();
        String paymentStep = mvc.perform(postSingleSeat(outbound, session)
                        .param("roundTrip", "true")
                        .param("returnTicketId", inbound.getId().toString())
                        .param("returnDate", inbound.getDepartureTime().toLocalDate().toString())
                        .param("passengers[0].returnSeatNumber", inbound.getSeatNumber()))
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
        assertTrue(cancelled.getTickets().isEmpty());
        for (Long id : java.util.List.of(outbound.getId(), inbound.getId())) {
            Ticket returned = tickets.findById(id).orElseThrow();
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

    @ParameterizedTest
    @ValueSource(strings = {"only-letters", "12345678", "1234567890123456", "0900+000000", "09--00-00-00-00", "(028 1234-5678"})
    void invalidBookingPhoneLeavesSeatAvailable(String phone) throws Exception {
        Ticket available = seat(TransportType.AIR, "TEST-PHONE", LocalDateTime.now().plusDays(5), "Test A", "Test B", "01");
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
    @ValueSource(strings = {"+84 912-345-678", "0912.345.678", "(028) 1234-5678"})
    void acceptsFormattedBookingPhone(String phone) throws Exception {
        Ticket available = seat(TransportType.TRAIN, "TEST-PHONE", LocalDateTime.now().plusDays(5), "Test A", "Test B", "01");
        var response = mvc.perform(postSingleSeat(available, new MockHttpSession(), phone))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        assertEquals(phone, reservations.findByBookingCode(response.getRedirectedUrl().split("/")[2])
                .orElseThrow().getCustomerPhone());
    }

    private String holdSingleSeat(Ticket seat, MockHttpSession session) throws Exception {
        var response = mvc.perform(postSingleSeat(seat, session))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        return response.getRedirectedUrl().split("/")[2];
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postSingleSeat(Ticket seat, MockHttpSession guest) {
        return postSingleSeat(seat, guest, "0900000000");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postSingleSeat(Ticket seat, MockHttpSession guest, String phone) {
        return post("/reservations/book").session(guest).with(traveler()).with(csrf())
                        .param("ticketId", seat.getId().toString()).param("transportType", seat.getTransportType().name())
                        .param("departurePlace", seat.getDeparturePlace()).param("arrivalPlace", seat.getArrivalPlace())
                        .param("vehicleCode", seat.getVehicleCode()).param("departureDate", seat.getDepartureTime().toLocalDate().toString())
                        .param("customerName", "Demo").param("customerPhone", phone)
                        .param("customerEmail", "demo@example.invalid").param("passengers[0].fullName", "Demo")
                        .param("passengers[0].idCard", "001200001234").param("passengers[0].passengerType", "ADULT")
                        .param("passengers[0].seatNumber", seat.getSeatNumber());
    }

}
