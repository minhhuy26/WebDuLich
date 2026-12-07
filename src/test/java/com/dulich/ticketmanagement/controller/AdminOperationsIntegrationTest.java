package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.ReservationApproval;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.tickets.first-departure=2000-01-01", "app.demo-data.enabled=false", "spring.jpa.hibernate.ddl-auto=none"})
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "booking.sql.tests", matches = "true")
class AdminOperationsIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private EntityManager em;
    @Autowired private PasswordEncoder passwordEncoder;
    @MockBean private EmailService email;
    @MockBean private TaskScheduler scheduler;

    @ParameterizedTest
    @EnumSource(TransportType.class)
    void inventoryTypeFilterKeepsAvailableHeldAndIssuedPositions(TransportType type) throws Exception {
        var heldOrder=reservation(LocalDateTime.now().plusMinutes(15));heldOrder.setTransportType(type);
        var held=heldTicket(heldOrder);
        var issuedOrder=reservation(LocalDateTime.now().plusMinutes(15));issuedOrder.setTransportType(type);issuedOrder.setStatus(ReservationStatus.CONFIRMED);
        var issued=heldTicket(issuedOrder);issued.setStatus(TicketStatus.ISSUED);issued.setTicketCode("ETK-FILTER-"+shortId());
        var free=new TripSeat();free.setTrip(held.getSeat().getTrip());free.setSeatNumber("02A");free.setSeatClass("ECONOMY");free.setBasePrice(BigDecimal.valueOf(100000));em.persist(free);
        var other=reservation(LocalDateTime.now().plusMinutes(15));other.setTransportType(type==TransportType.AIR?TransportType.TRAIN:TransportType.AIR);heldTicket(other);
        em.flush();em.clear();
        var page=mvc.perform(get("/admin/tickets").param("type",type.name()).with(user("filter-staff").roles("OPERATOR")))
                .andExpect(status().isOk()).andReturn().getModelAndView();
        @SuppressWarnings("unchecked") var actual=(java.util.List<TripSeat>)page.getModel().get("tickets");
        assertEquals(java.util.Set.of(free.getId(),held.getSeat().getId(),issued.getSeat().getId()),actual.stream().map(TripSeat::getId).collect(java.util.stream.Collectors.toSet()));
        assertTrue(actual.stream().allMatch(t->t.getTransportType()==type));
        assertEquals(java.util.Set.of(TicketStatus.AVAILABLE,TicketStatus.HELD,TicketStatus.ISSUED),actual.stream().map(TripSeat::getStatus).collect(java.util.stream.Collectors.toSet()));
        @SuppressWarnings("unchecked") var trips=(java.util.List<TripSeat>)page.getModel().get("trips");
        assertEquals(2,trips.size());
    }

    @Test
    void publicAndAdminAccountFormsPreserveRolesAndPasswordHandling() throws Exception {
        String travelerName = "test-traveler-" + shortId();
        String password = "test-password";
        mvc.perform(post("/register").with(csrf()).param("username", travelerName).param("password", password)
                        .param("confirmPassword", password).param("agreeTerms", "true")
                        .param("fullName", "Khách thử đăng ký").param("email", travelerName + "@example.invalid"))
                .andExpect(redirectedUrl("/login?registered=true"));
        User traveler = em.createQuery("SELECT u FROM User u WHERE u.username = :username", User.class)
                .setParameter("username", travelerName).getSingleResult();
        assertEquals(UserRole.ROLE_TRAVELER, traveler.getRole());
        assertTrue(passwordEncoder.matches(password, traveler.getPassword()));

        String staffName = "test-operator-" + shortId();
        var admin = user("admin").roles("ADMIN");
        mvc.perform(post("/admin/users/new").with(admin).with(csrf()).param("username", staffName)
                        .param("password", password).param("fullName", "Nhân viên thử tạo")
                        .param("email", staffName + "@example.invalid").param("phone", "").param("role", "ROLE_OPERATOR"))
                .andExpect(redirectedUrl("/admin/users")).andExpect(flash().attributeExists("successMessage"));
        User staff = em.createQuery("SELECT u FROM User u WHERE u.username = :username", User.class)
                .setParameter("username", staffName).getSingleResult();
        assertEquals(UserRole.ROLE_OPERATOR, staff.getRole());
        assertTrue(passwordEncoder.matches(password, staff.getPassword()));
        mvc.perform(post("/admin/users/{id}/toggle-status", staff.getId()).with(admin).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.refresh(staff);
        assertEquals(Boolean.FALSE, staff.getStatus());
    }

    @Test
    void dashboardSignalsBothKindsOfNewAppointmentsUntilStaffHandlesThem() throws Exception {
        User staff = operator();
        var staffLogin = user(staff.getUsername()).roles("OPERATOR");
        String indicatorId = "id=\"pending-appointment-notice\"";
        mvc.perform(get("/admin").with(staffLogin))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString(indicatorId))));

        Reservation order = reservation(LocalDateTime.now().plusMinutes(15));
        order.setHasConsultation(true);
        order.setConsultationDate(nextConsultationTime());
        order.setConsultationStatus(AppointmentStatus.PENDING);
        order.setAssignedConsultant(staff);

        Appointment appointment = new Appointment();
        appointment.setAppointmentCode("APPT-" + shortId());
        appointment.setCustomerName("Khách thử lịch hẹn");
        appointment.setPhone("0900000001");
        appointment.setPreferredDate(nextConsultationTime().plusHours(1));
        appointment.setAssignedOperator(staff);
        em.persist(appointment);
        em.flush();

        mvc.perform(get("/admin").with(staffLogin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("2 lịch hẹn mới chờ tiếp nhận")));

        mvc.perform(post("/admin/appointments/{id}/status", order.getId()).with(staffLogin).with(csrf())
                        .param("status", "CONFIRMED"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/admin").with(staffLogin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("1 lịch hẹn mới chờ tiếp nhận")));

        mvc.perform(post("/admin/appointments/standalone/{id}/status", appointment.getId()).with(staffLogin).with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/admin").with(staffLogin)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString(indicatorId))));
    }

    @Test
    void consultationFromBookingDetailsUsesSeeOtherAndPreservesFeedback() throws Exception {
        operator();
        Reservation order = reservation(LocalDateTime.now().plusMinutes(15));
        String location = "/reservations/" + order.getBookingCode();
        DateTimeFormatter formDateTime = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
        var session = new org.springframework.mock.web.MockHttpSession();
        String day = nextConsultationTime().toLocalDate().toString();

        mvc.perform(get("/appointments/availability").param("date", day))
                .andExpect(status().isOk()).andExpect(jsonPath("$.times").isArray());
        mvc.perform(get("/appointments/availability").param("date", day).param("bookingCode", order.getBookingCode()))
                .andExpect(status().isForbidden());
        mvc.perform(post(location + "/consultation").session(session).with(csrf())
                        .param("phone", order.getCustomerPhone())
                        .param("consultationDate", nextConsultationTime().format(formDateTime)))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(location))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(AppointmentStatus.PENDING, order.getConsultationStatus());
        mvc.perform(get("/appointments/success").param("code", order.getBookingCode()).session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString(order.getConsultationCode())));
        mvc.perform(get("/appointments/availability").param("date", day).param("bookingCode", order.getBookingCode()).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.times").isArray());

        mvc.perform(post(location + "/consultation").with(csrf())
                        .param("phone", order.getCustomerPhone())
                        .param("consultationDate", "2000-01-01T10:00"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(location))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    private LocalDateTime nextConsultationTime() {
        LocalDate day = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusWeeks(1);
        return day.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).atTime(10, 0);
    }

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
        assertNull(em.find(Reservation.class, order.getId()).getApproval());

        mvc.perform(post(path).with(user(first.getUsername()).roles("OPERATOR")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post(path).with(user(second.getUsername()).roles("OPERATOR")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();

        ReservationApproval approval = em.find(Reservation.class, order.getId()).getApproval();
        Reservation saved = em.find(Reservation.class, order.getId());
        assertEquals(order.getId(), approval.getReservationId());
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
        assertNull(em.find(Reservation.class, order.getId()).getApproval());
    }

    @Test
    void csvSeparatesPaymentSourcesAndUsesInclusiveDatesForStaffOnly() throws Exception {
        LocalDate day = LocalDate.now();
        Reservation order = reservation(LocalDateTime.now().plusMinutes(15));
        TransDetail sandbox = transaction(order, "VNP", "VNPAY-91234", PaymentStatus.SUCCESS, day.atStartOfDay());
        TransDetail simulated = transaction(order, "PAY", "VNPAY-REF-88776655", PaymentStatus.SUCCESS, day.atTime(23, 59));
        TransDetail pending = transaction(order, "REFUND-", "REFUND-FEE-10000", PaymentStatus.PENDING, day.atTime(13, 0));
        pending.setNote("Yêu cầu hoàn tiền VNPAY Sandbox. Cần đối soát và hoàn tiền thủ công.");
        TransDetail legacyTicketRefund = transaction(order, "REFUND-", "REFUND-TICKET-1", PaymentStatus.PENDING, day.atTime(14, 0));
        legacyTicketRefund.setNote("Hoàn tiền giao dịch VNPAY cũ, chờ đối soát.");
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
        assertTrue(revenue.lines().anyMatch(line -> line.contains(legacyTicketRefund.getPaymentCode()) && line.contains("100000.00,0,0,0,100000.00")));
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

    @Test
    void adminCancelHeldOrderOmitsNullReasonWhenBlank() throws Exception {
        Reservation withoutReason = reservation(LocalDateTime.now().plusMinutes(15));
        heldTicket(withoutReason);
        Reservation withReason = reservation(LocalDateTime.now().plusMinutes(15));
        heldTicket(withReason);
        em.flush();

        var staff = user("staff").roles("OPERATOR");
        mvc.perform(post("/admin/reservations/{code}/cancel", withoutReason.getBookingCode()).with(staff).with(csrf()))
                .andExpect(redirectedUrl("/admin/reservations"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/admin/reservations/{code}/cancel", withReason.getBookingCode()).with(staff).with(csrf())
                        .param("reason", "  Khách yêu cầu  "))
                .andExpect(redirectedUrl("/admin/reservations"))
                .andExpect(flash().attributeExists("successMessage"));
        em.flush();
        em.clear();

        Reservation savedWithoutReason = em.find(Reservation.class, withoutReason.getId());
        assertEquals(ReservationStatus.CANCELLED, savedWithoutReason.getStatus());
        assertEquals("Hủy bởi Điều hành hệ thống", savedWithoutReason.getCancelReason());

        Reservation savedWithReason = em.find(Reservation.class, withReason.getId());
        assertEquals(ReservationStatus.CANCELLED, savedWithReason.getStatus());
        assertEquals("Hủy bởi Điều hành hệ thống: Khách yêu cầu", savedWithReason.getCancelReason());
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
        em.persist(ticket.getSeat());
        ticket.getPassenger().setSequence(1);
        em.persist(ticket);
        return ticket;
    }

    private String shortId() {
        return UUID.randomUUID().toString().substring(0, 10);
    }
}
