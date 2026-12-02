package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.*;
import com.dulich.ticketmanagement.service.AdminOperationsService;
import com.dulich.ticketmanagement.service.AppointmentService;
import com.dulich.ticketmanagement.service.ReservationService;
import com.dulich.ticketmanagement.service.TicketOperationsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final ReservationRepository reservationRepository;
    private final ReservationService reservationService;
    private final TicketRepository ticketRepository;
    private final AppointmentService appointmentService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminOperationsService adminOperationsService;
    private final TicketOperationsService ticketOperations;

    @Autowired
    public AdminController(ReservationRepository reservationRepository,
                           ReservationService reservationService,
                           TicketRepository ticketRepository,
                           AppointmentService appointmentService,
                           UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           AdminOperationsService adminOperationsService, TicketOperationsService ticketOperations) {
        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
        this.ticketRepository = ticketRepository;
        this.appointmentService = appointmentService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminOperationsService = adminOperationsService;
        this.ticketOperations = ticketOperations;
    }

    // 1. DASHBOARD QUẢN TRỊ TỔNG QUAN
    @GetMapping
    public String dashboard(Model model) {
        long totalReservations = reservationRepository.count();
        long confirmedCount = reservationRepository.countByStatus(ReservationStatus.CONFIRMED);
        long holdingCount = reservationRepository.countByStatus(ReservationStatus.CREATED);
        BigDecimal totalRevenue = reservationRepository.calculateTotalRevenue();
        long totalAppointments = appointmentService.count();
        long totalTickets = ticketRepository.count();
        long totalUsers = userRepository.count();

        List<Reservation> recentReservations = reservationRepository.findAllWithDetails();
        if (recentReservations.size() > 10) {
            recentReservations = recentReservations.subList(0, 10);
        }

        List<Reservation> recentAppointments = appointmentService.findAll();
        if (recentAppointments.size() > 5) {
            recentAppointments = recentAppointments.subList(0, 5);
        }

        model.addAttribute("totalReservations", totalReservations);
        model.addAttribute("confirmedCount", confirmedCount);
        model.addAttribute("holdingCount", holdingCount);
        model.addAttribute("totalRevenue", totalRevenue != null ? totalRevenue : BigDecimal.ZERO);
        model.addAttribute("totalAppointments", totalAppointments);
        model.addAttribute("pendingAppointments", appointmentService.countPending());
        model.addAttribute("totalTickets", totalTickets);
        model.addAttribute("totalUsers", totalUsers);
        model.addAttribute("recentReservations", recentReservations);
        model.addAttribute("recentAppointments", recentAppointments);
        model.addAttribute("recentStandaloneAppointments", appointmentService.findStandalone(null).stream().limit(5).toList());
        if (!model.containsAttribute("reportFrom")) {
            model.addAttribute("reportFrom", LocalDate.now().withDayOfMonth(1));
        }
        if (!model.containsAttribute("reportThrough")) {
            model.addAttribute("reportThrough", LocalDate.now());
        }

        return "admin/dashboard";
    }

    // 2. QUẢN LÝ ĐƠN ĐẶT CHỖ
    @GetMapping("/reservations")
    public String listReservations(@RequestParam(value = "type", required = false) TransportType type,
                                   @RequestParam(value = "status", required = false) ReservationStatus status,
                                   Model model) {
        List<Reservation> list;
        if (type != null) {
            list = reservationRepository.findByTransportTypeOrderByCreatedAtDesc(type);
        } else if (status != null) {
            list = reservationRepository.findByStatusOrderByCreatedAtDesc(status);
        } else {
            list = reservationRepository.findAllWithDetails();
        }

        model.addAttribute("reservations", list);
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("reservationStatuses", ReservationStatus.values());
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedStatus", status);
        Map<Long, ReservationApproval> approvals = adminOperationsService.approvals();
        model.addAttribute("approvals", approvals);
        model.addAttribute("approvableIds", adminOperationsService.approvableIds(list, approvals.keySet()));

        return "admin/manage_reservations";
    }

    @PostMapping("/reservations/{code}/approve")
    public String approveReservation(@PathVariable("code") String bookingCode, Principal principal,
                                     RedirectAttributes redirectAttributes) {
        try {
            adminOperationsService.approveReservation(bookingCode, principal.getName());
            redirectAttributes.addFlashAttribute("successMessage", "Đã duyệt nghiệp vụ cho đơn " + bookingCode + ".");
        } catch (BusinessException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reservations";
    }

    @GetMapping("/reports/{kind}.csv")
    public Object downloadReport(@PathVariable String kind,
                                 @RequestParam(defaultValue = "") String from,
                                 @RequestParam(defaultValue = "") String through,
                                 RedirectAttributes redirectAttributes) {
        String report;
        String filename;
        try {
            LocalDate firstDay = LocalDate.parse(from);
            LocalDate lastDay = LocalDate.parse(through);
            switch (kind) {
                case "revenue" -> {
                    report = adminOperationsService.exportRevenue(firstDay, lastDay);
                    filename = "bao-cao-doanh-thu";
                }
                case "operations" -> {
                    report = adminOperationsService.exportOperations(firstDay, lastDay);
                    filename = "bao-cao-van-hanh";
                }
                default -> throw new ResourceNotFoundException("Không tìm thấy loại báo cáo.");
            }
        } catch (BusinessException | DateTimeParseException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", "Chọn khoảng ngày hợp lệ để xuất báo cáo.");
            redirectAttributes.addFlashAttribute("reportFrom", from);
            redirectAttributes.addFlashAttribute("reportThrough", through);
            return "redirect:/admin#reports";
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(filename + "-" + from + "-" + through + ".csv").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(report);
    }

    @PostMapping("/reservations/{code}/cancel")
    public String cancelReservationAdmin(@PathVariable("code") String bookingCode,
                                         @RequestParam(value = "reason", required = false) String reason,
                                         RedirectAttributes redirectAttributes) {
        try {
            reservationService.cancelReservation(bookingCode, "Hủy bởi Điều hành hệ thống: " + reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy đơn vé " + bookingCode);
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reservations";
    }

    // 3. QUẢN LÝ KHO VÉ & PHƯƠNG TIỆN (TICKETS INVENTORY)
    @GetMapping("/tickets")
    public String listTickets(@RequestParam(value = "type", required = false) TransportType type, Model model) {
        List<Ticket> list;
        if (type != null) {
            list = ticketRepository.findByTransportTypeAndStatus(type, TicketStatus.AVAILABLE);
        } else {
            list = ticketRepository.findAll();
        }

        model.addAttribute("tickets", list);
        model.addAttribute("trips", com.dulich.ticketmanagement.service.TripInventory.upcomingTrips(list));
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("selectedType", type);
        model.addAttribute("newTicket", new Ticket());

        return "admin/manage_tickets";
    }

    @PostMapping("/tickets/new")
    public String createTicket(@ModelAttribute("newTicket") Ticket ticket,
                               @RequestParam("depDate") @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate depDate,
                               @RequestParam("depHour") int depHour,
                               @RequestParam("depMinute") int depMinute,
                               @RequestParam(value = "durationHours", defaultValue = "3") int durationHours,
                               RedirectAttributes redirectAttributes) {
        try {
            ticketOperations.createTicket(ticket, depDate, depHour, depMinute, durationHours);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm vé vào kho.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/tickets";
    }

    @PostMapping("/tickets/{id}/schedule")
    public String changeTripSchedule(@PathVariable long id,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime departure,
                                     @RequestParam(defaultValue = "") String notice,
                                     @RequestParam(defaultValue = "false") boolean restore, RedirectAttributes flash) {
        try {
            if (!restore && departure == null) {
                throw new BusinessException("Vui lòng nhập giờ khởi hành dự kiến.");
            }
            ticketOperations.changeSchedule(id, restore ? null : departure, notice);
            flash.addFlashAttribute("successMessage", "Đã cập nhật giờ khởi hành cho toàn bộ ghế của chuyến.");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/tickets";
    }

    @GetMapping("/tickets/rules")
    public String fareRules(@RequestParam(defaultValue = "AIR") TransportType type, Model model) {
        model.addAttribute("rules", ticketOperations.getPolicy(type));
        model.addAttribute("types", TransportType.values());
        return "admin/fare_rules";
    }

    @PostMapping("/tickets/rules")
    public String updateFareRules(@RequestParam TransportType type, @RequestParam BigDecimal serviceFee,
                                  @RequestParam int early, @RequestParam int standard,
                                  @RequestParam(defaultValue = "0") int late, @RequestParam int exchange,
                                  @RequestParam(defaultValue = "0") int advanceHours,
                                  @RequestParam(defaultValue = "0") int advanceSeats, RedirectAttributes flash) {
        try {
            ticketOperations.savePolicy(type, serviceFee, early, standard, late, exchange, advanceHours, advanceSeats);
            flash.addFlashAttribute("successMessage", "Đã lưu quy tắc cho " + type.getShortName() + ".");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/tickets/rules?type=" + type.name();
    }

    // 4. QUẢN LÝ LỊCH HẸN TƯ VẤN (APPOINTMENTS GẮN LIỀN VỚI ĐƠN ĐẶT VÉ)
    @GetMapping("/appointments")
    public String manageAppointments(Model model) {
        model.addAttribute("appointments", appointmentService.findAll());
        model.addAttribute("standaloneAppointments", appointmentService.findStandalone(null));
        model.addAttribute("operators", userRepository.findByRole(UserRole.ROLE_OPERATOR).stream()
                .filter(user -> Boolean.TRUE.equals(user.getStatus())).toList());
        model.addAttribute("statuses", AppointmentStatus.values());
        model.addAttribute("workingDays", appointmentService.findUpcomingWorkingDays());
        return "admin/manage_appointments";
    }

    @PostMapping("/appointments/{id}/status")
    public String updateAppointmentStatus(@PathVariable("id") Long id,
                                          @RequestParam("status") AppointmentStatus status,
                                          @RequestParam(value = "operatorId", required = false) Long operatorId,
                                          RedirectAttributes redirectAttributes) {
        try {
            appointmentService.updateStatus(id, status, operatorId);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật trạng thái cuộc hẹn thành công!");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/appointments";
    }

    @PostMapping("/appointments/standalone/{id}/status")
    public String updateStandaloneAppointmentStatus(@PathVariable Long id,
                                                    @RequestParam AppointmentStatus status,
                                                    @RequestParam(required = false) Long operatorId,
                                                    RedirectAttributes redirectAttributes) {
        try {
            appointmentService.updateStandaloneStatus(id, status, operatorId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật lịch hẹn.");
        } catch (BusinessException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/appointments";
    }

    @PostMapping("/appointments/work-schedule")
    public String updateWorkingDay(@RequestParam long operatorId,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                   @RequestParam(defaultValue = "false") boolean dayOff,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime start,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime end,
                                   RedirectAttributes redirectAttributes) {
        try {
            appointmentService.setWorkingDay(operatorId, date, dayOff, start, end);
            redirectAttributes.addFlashAttribute("successMessage", "Đã lưu lịch làm việc của tư vấn viên.");
        } catch (BusinessException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/appointments";
    }

    // 5. QUẢN LÝ TÀI KHOẢN NGƯỜI DÙNG & PHÂN QUYỀN RBAC (CHỈ ROLE_ADMIN)
    @GetMapping("/users")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public String listUsers(Model model) {
        model.addAttribute("users", userRepository.findAll());
        model.addAttribute("roles", UserRole.values());
        return "admin/manage_users";
    }

    @PostMapping("/users/new")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public String createUser(@RequestParam("username") String username,
                             @RequestParam("password") String rawPassword,
                             @RequestParam("fullName") String fullName,
                             @RequestParam("email") String email,
                             @RequestParam("phone") String phone,
                             @RequestParam("role") UserRole role,
                             RedirectAttributes redirectAttributes) {
        try {
            String cleanUsername = username != null ? username.trim() : "";
            String cleanEmail = email != null ? email.trim() : "";
            if (cleanUsername.isEmpty() || cleanEmail.isEmpty()) {
                redirectAttributes.addFlashAttribute("errorMessage", "Tên đăng nhập và email không được để trống!");
                return "redirect:/admin/users";
            }
            if (rawPassword == null || rawPassword.trim().length() < 6) {
                redirectAttributes.addFlashAttribute("errorMessage", "Mật khẩu phải có độ dài từ 6 ký tự trở lên!");
                return "redirect:/admin/users";
            }
            if (userRepository.existsByUsername(cleanUsername)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Tên đăng nhập đã tồn tại!");
                return "redirect:/admin/users";
            }
            if (userRepository.existsByEmail(cleanEmail)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Email này đã được sử dụng cho tài khoản khác!");
                return "redirect:/admin/users";
            }
            User user = new User(cleanUsername, passwordEncoder.encode(rawPassword), fullName.trim(), cleanEmail, phone != null ? phone.trim() : null, role);
            userRepository.save(user);
            redirectAttributes.addFlashAttribute("successMessage", "Tạo tài khoản mới thành công!");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/toggle-status")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public String toggleUserStatus(@PathVariable("id") Long id,
                                   org.springframework.security.core.Authentication auth,
                                   RedirectAttributes redirectAttributes) {
        User target = userRepository.findById(id).orElse(null);
        if (target == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy tài khoản!");
            return "redirect:/admin/users";
        }
        if (auth != null && target.getUsername().equals(auth.getName())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể tự khóa tài khoản quản trị đang đăng nhập!");
            return "redirect:/admin/users";
        }
        boolean nextStatus = !Boolean.TRUE.equals(target.getStatus());
        target.setStatus(nextStatus);
        userRepository.save(target);
        redirectAttributes.addFlashAttribute("successMessage",
                (nextStatus ? "Đã mở khóa" : "Đã khóa") + " tài khoản " + target.getUsername() + "!");
        return "redirect:/admin/users";
    }
}
