package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.service.EmailService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {"app.demo-data.enabled=false", "spring.jpa.hibernate.ddl-auto=none"})
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "booking.sql.tests", matches = "true")
class RoundTripBookingTest {
    @Autowired MockMvc mvc;
    @Autowired TicketRepository tickets;
    @Autowired ReservationRepository reservations;
    @Autowired EntityManager em;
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
        Ticket out = seat(TransportType.TRAIN, "PRICE-OUT", day.atTime(8, 0), "Price A", "Price B", "01");
        out.setArrivalTime(day.plusDays(1).atStartOfDay());
        Ticket back = seat(TransportType.TRAIN, "PRICE-BACK", day.plusDays(3).atTime(15, 30), "Price B", "Price A", "01");
        // Legacy stored totals and admin-entered fees can differ from the passenger pricing rule.
        for (Ticket ticket : java.util.List.of(out, back)) {
            ticket.setServiceFee(BigDecimal.ZERO);
            ticket.setExtraFee(BigDecimal.valueOf(15000));
            ticket.setFinalPrice(BigDecimal.valueOf(500000));
        }
        em.flush();
        String arrivalDate = day.plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        mvc.perform(get("/catalog").param("type", "TRAIN").param("departurePlace", "Price A")
                        .param("arrivalPlace", "Price B").param("departureDate", day.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">00:00<")))
                .andExpect(content().string(containsString(">" + arrivalDate + "<")))
                .andExpect(content().string(containsString(">16 giờ<")))
                .andExpect(content().string(containsString("525.000")))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*data-price=\"525000(?:\\.0+)?\".*")));
        mvc.perform(get("/reservations/return").param("ticketId", out.getId().toString())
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
        mvc.perform(get("/reservations/book").param("ticketId", stale.getId().toString()).param("passengers", "2"))
                .andExpect(status().isOk()).andExpect(model().attribute("enoughSeats", false));
        mvc.perform(get("/reservations/return").param("ticketId", out.getId().toString())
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
        mvc.perform(get("/reservations/return").param("ticketId", out.getId().toString())
                .param("returnDate", date.toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("returnTicketId=" + back.getId())));
        String form = mvc.perform(get("/reservations/book").param("ticketId", out.getId().toString())
                .param("returnTicketId", back.getId().toString()).param("returnDate",date.toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("passengers[1].returnSeatNumber")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var json = java.util.regex.Pattern.compile("<script[^>]*id=\"seatPrices\"[^>]*>(.*?)</script>", java.util.regex.Pattern.DOTALL).matcher(form);
        assertTrue(json.find());
        var quotes = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json.group(1));
        assertEquals(type == TransportType.AIR ? 620000 : 510000, quotes.get(out.getId().toString()).get("ADULT").intValue());
        mvc.perform(get("/reservations/return").param("ticketId", out.getId().toString())
                .param("returnDate",date.minusDays(1).toString()).param("passengers","2"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/reservations/return").param("ticketId", out.getId().toString())
                .param("returnDate",date.toString()).param("passengers","3"))
                .andExpect(status().isOk()).andExpect(model().attribute("choices", org.hamcrest.Matchers.empty()));
        var posted = post("/reservations/book").session(guest).with(csrf())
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
        String detail = mvc.perform(posted).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        em.flush();
        em.clear();
        String code = detail.substring(detail.lastIndexOf('/') + 1);
        Reservation order = reservations.findByBookingCodeWithTickets(code).orElseThrow();
        assertEquals(4, order.getTickets().size());
        assertEquals(2, order.getPassengerCount());
        assertEquals(0, order.getTotalAmount().compareTo(BigDecimal.valueOf(type == TransportType.AIR ? 2230000 : 1790000)));
        mvc.perform(get(detail).session(guest)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-countdown-target=")))
                .andExpect(content().string(containsString("simulatePayment")));
        mvc.perform(post("/payments/process").session(guest).with(csrf()).param("bookingCode",code)
                .param("amount",order.getTotalAmount().toPlainString()).param("paymentMethod","VNPAY"))
                .andExpect(redirectedUrl(detail));
        em.flush();
        em.clear();
        var issued = reservations.findByBookingCodeWithTickets(code).orElseThrow().getTickets();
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
                .andExpect(redirectedUrl(detail));
        mvc.perform(post(detail + "/cancel").session(other).with(csrf())).andExpect(redirectedUrl(detail));
        em.flush();
        em.clear();
        for (Ticket ticket : issued) {
            Ticket free = tickets.findById(ticket.getId()).orElseThrow();
            assertEquals(TicketStatus.AVAILABLE, free.getStatus());
            assertNull(free.getReservation());
        }
    }
}
