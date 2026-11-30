package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.ReservationApproval;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.entity.enums.UserRole;
import com.dulich.ticketmanagement.service.EmailService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.demo-data.enabled=false", "spring.jpa.hibernate.ddl-auto=none"})
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "booking.sql.tests", matches = "true")
class AdminOperationsIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private EntityManager em;
    @MockBean private EmailService email;
    @MockBean private TaskScheduler scheduler;

    @Test
    void onlyStaffCanApproveOnceWithoutConfirmingPaymentOrIssuingTickets() throws Exception {
        User first = operator();
        User second = operator();
        Reservation order = reservation(LocalDateTime.now().plusMinutes(15));
        Ticket held = heldTicket(order);
        em.flush();
        String path = "/admin/reservations/" + order.getBookingCode() + "/approve";

        mvc.perform(post(path).with(user("traveler").roles("TRAVELER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).with(user(first.getUsername()).roles("OPERATOR")))
                .andExpect(status().isForbidden());
        assertNull(em.find(ReservationApproval.class, order.getId()));

        mvc.perform(post(path).with(user(first.getUsername()).roles("OPERATOR")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post(path).with(user(second.getUsername()).roles("OPERATOR")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();

        ReservationApproval approval = em.find(ReservationApproval.class, order.getId());
        Reservation saved = em.find(Reservation.class, order.getId());
        assertEquals(first.getId(), approval.getApprovedBy().getId());
        assertNotNull(approval.getApprovedAt());
        assertEquals(ReservationStatus.CREATED, saved.getStatus());
        assertTrue(saved.getTransDetails().isEmpty());
        Ticket ticket = em.find(Ticket.class, held.getId());
        assertEquals(TicketStatus.HELD, ticket.getStatus());
        assertNull(ticket.getQrCodeData());
        mvc.perform(get("/admin/reservations").with(user(first.getUsername()).roles("OPERATOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đã duyệt")));
    }

    @Test
    void expiredHoldCannotBeApprovedEvenBeforeTheCleanupJobRuns() throws Exception {
        User staff = operator();
        Reservation order = reservation(LocalDateTime.now().minusMinutes(1));
        em.flush();
        mvc.perform(post("/admin/reservations/{code}/approve", order.getBookingCode())
                        .with(user(staff.getUsername()).roles("OPERATOR")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
        assertNull(em.find(ReservationApproval.class, order.getId()));
    }

    @Test
    void csvSeparatesPaymentSourcesAndUsesInclusiveDatesForStaffOnly() throws Exception {
        LocalDate day = LocalDate.now();
        Reservation order = reservation(LocalDateTime.now().plusMinutes(15));
        TransDetail sandbox = transaction(order, "VNP", "VNPAY-91234", PaymentStatus.SUCCESS, day.atStartOfDay());
        TransDetail simulated = transaction(order, "PAY", "VNPAY-REF-88776655", PaymentStatus.SUCCESS, day.atTime(23, 59));
        TransDetail pending = transaction(order, "REFUND-", "REFUND-FEE-10000", PaymentStatus.PENDING, day.atTime(13, 0));
        pending.setNote("Yêu cầu hoàn tiền VNPAY Sandbox. Cần đối soát và hoàn tiền thủ công.");
        TransDetail outside = transaction(order, "PAY", "SIM-789", PaymentStatus.SUCCESS, day.plusDays(1).atStartOfDay());
        em.flush();

        mvc.perform(get("/admin/reports/revenue.csv").param("from", day.toString()).param("through", day.toString())
                        .with(user("traveler").roles("TRAVELER")))
                .andExpect(status().isForbidden());
        var revenue = mvc.perform(get("/admin/reports/revenue.csv").param("from", day.toString()).param("through", day.toString())
                        .with(user("staff").roles("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("bao-cao-doanh-thu")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(revenue.startsWith("\uFEFF"));
        assertTrue(revenue.lines().anyMatch(line -> line.contains(sandbox.getPaymentCode()) && line.contains("100000.00,100000.00,0,0,0")));
        assertTrue(revenue.lines().anyMatch(line -> line.contains(simulated.getPaymentCode()) && line.contains("100000.00,0,100000.00,0,0")));
        assertTrue(revenue.lines().anyMatch(line -> line.contains(pending.getPaymentCode()) && line.contains("100000.00,0,0,0,100000.00")));
        assertTrue(revenue.lines().noneMatch(line -> line.contains(outside.getPaymentCode())));

        mvc.perform(get("/admin/reports/operations.csv").param("from", day.toString()).param("through", day.toString())
                        .with(user("staff").roles("OPERATOR")))
                .andExpect(status().isOk()).andExpect(content().string(containsString(order.getBookingCode())))
                .andExpect(content().string(containsString("\"' =2+3\"")))
                .andExpect(content().string(not(containsString(order.getCustomerEmail()))));
        mvc.perform(get("/admin/reports/operations.csv").param("from", day.plusDays(1).toString()).param("through", day.toString())
                        .with(user("staff").roles("OPERATOR")))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
    }

    private User operator() {
        String username = "test-admin-" + shortId();
        User user = new User(username, "unused", "Nhân viên thử nghiệm", username + "@example.invalid", "0900000000", UserRole.ROLE_OPERATOR);
        em.persist(user);
        return user;
    }

    private Reservation reservation(LocalDateTime expiresAt) {
        Reservation order = new Reservation();
        order.setBookingCode("TEST-OPS-" + shortId());
        order.setCustomerName("Customer data");
        order.setCustomerPhone("0900000000");
        order.setCustomerEmail("ops-customer@example.invalid");
        order.setTransportType(TransportType.AIR);
        order.setDeparturePlace(" =2+3");
        order.setArrivalPlace("Đà Nẵng");
        order.setDepartureDate(LocalDateTime.now().plusDays(10));
        order.setHoldExpiresAt(expiresAt);
        order.setTotalAmount(BigDecimal.valueOf(100_000));
        em.persist(order);
        return order;
    }

    private TransDetail transaction(Reservation order, String codePrefix, String reference, PaymentStatus status, LocalDateTime time) {
        String code = "VNP".equals(codePrefix) ? "VNP" + order.getId() : codePrefix + shortId();
        TransDetail transaction = new TransDetail(order, code, new BigDecimal("100000.00"),
                PaymentMethod.VNPAY, status, reference, "Kiểm thử");
        transaction.setTransactionTime(time);
        em.persist(transaction);
        return transaction;
    }

    private Ticket heldTicket(Reservation order) {
        Ticket ticket = new Ticket();
        ticket.setVehicleCode("A" + shortId());
        ticket.setVehicleName("Chuyến kiểm thử");
        ticket.setTransportType(order.getTransportType());
        ticket.setDeparturePlace(order.getDeparturePlace());
        ticket.setArrivalPlace(order.getArrivalPlace());
        ticket.setRouteInfo(order.getDeparturePlace() + " - " + order.getArrivalPlace());
        ticket.setDepartureTime(order.getDepartureDate());
        ticket.setArrivalTime(order.getDepartureDate().plusHours(2));
        ticket.setSeatClass("ECONOMY");
        ticket.setSeatNumber("01A");
        ticket.setPassengerName("Customer data");
        ticket.setPassengerType(PassengerType.ADULT);
        ticket.setBasePrice(order.getTotalAmount());
        ticket.setFinalPrice(order.getTotalAmount());
        ticket.setStatus(TicketStatus.HELD);
        order.addTicket(ticket);
        em.persist(ticket);
        return ticket;
    }

    private String shortId() {
        return UUID.randomUUID().toString().substring(0, 10);
    }
}
