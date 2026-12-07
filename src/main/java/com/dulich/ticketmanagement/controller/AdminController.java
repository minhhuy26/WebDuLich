package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.dto.TicketInventoryDto;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.service.AdminOperationsService;
import com.dulich.ticketmanagement.service.AppointmentService;
import com.dulich.ticketmanagement.service.ReservationService;
import com.dulich.ticketmanagement.service.TicketOperationsService;
import com.dulich.ticketmanagement.service.UserAccountService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final ReservationService reservationService;
    private final AppointmentService appointmentService;
    private final AdminOperationsService adminOperationsService;
    private final TicketOperationsService ticketOperations;
    private final UserAccountService accounts;

    public AdminController(ReservationService reservationService, AppointmentService appointmentService,
                           AdminOperationsService adminOperationsService, TicketOperationsService ticketOperations,
                           UserAccountService accounts) {
        this.reservationService = reservationService;
        this.appointmentService = appointmentService;
        this.adminOperationsService = adminOperationsService;
        this.ticketOperations = ticketOperations;
        this.accounts = accounts;
    }

    // 1. DASHBOARD QUẢN TRỊ TỔNG QUAN
    @GetMapping
    public String dashboard(Model model) {
        var dashboard = adminOperationsService.dashboard();
        model.addAttribute("totalReservations", dashboard.totalReservations());
        model.addAttribute("confirmedCount", dashboard.confirmedCount());
        model.addAttribute("holdingCount", dashboard.holdingCount());
        model.addAttribute("totalRevenue", dashboard.totalRevenue());
        model.addAttribute("totalAppointments", dashboard.totalAppointments());
        model.addAttribute("pendingAppointments", dashboard.pendingAppointments());
        model.addAttribute("totalTickets", dashboard.totalTickets());
        model.addAttribute("totalUsers", dashboard.totalUsers());
        model.addAttribute("recentReservations", dashboard.recentReservations());
        model.addAttribute("recentAppointments", dashboard.recentAppointments());
        model.addAttribute("recentStandaloneAppointments", dashboard.recentStandaloneAppointments());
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
        var page = adminOperationsService.listReservations(type, status);
        model.addAttribute("reservations", page.reservations());
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("reservationStatuses", ReservationStatus.values());
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("approvals", page.approvals());
        model.addAttribute("approvableIds", page.approvableIds());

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
            String note = reason != null && !reason.isBlank()
                    ? "Hủy bởi Điều hành hệ thống: " + reason.strip()
                    : "Hủy bởi Điều hành hệ thống";
            reservationService.cancelReservation(bookingCode, note);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy đơn vé " + bookingCode);
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reservations";
    }

    // 3. QUẢN LÝ KHO VÉ & PHƯƠNG TIỆN (TICKETS INVENTORY)
    @GetMapping("/tickets")
    public String listTickets(@RequestParam(value = "type", required = false) TransportType type, Model model) {
        var inventory = ticketOperations.inventory(type);
        model.addAttribute("tickets", inventory.tickets());
        model.addAttribute("inventoryPrices", inventory.prices());
        model.addAttribute("trips", inventory.trips());
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("selectedType", type);
        model.addAttribute("newTicket", new TicketInventoryDto());

        return "admin/manage_tickets";
    }

    @PostMapping("/tickets/new")
    public String createTicket(@ModelAttribute("newTicket") TicketInventoryDto ticket,
                               @RequestParam("depDate") @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate depDate,
                               @RequestParam("depHour") int depHour,
                               @RequestParam("depMinute") int depMinute,
                               @RequestParam(value = "durationHours", defaultValue = "3") int durationHours,
                               RedirectAttributes redirectAttributes) {
        try {
            ticketOperations.createTicket(ticket.toEntity(), depDate, depHour, depMinute, durationHours);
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
        model.addAttribute("operators", accounts.activeOperators());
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
        model.addAttribute("users", accounts.findAll());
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
            accounts.createAccount(username, rawPassword, fullName, email, phone, role);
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
        try {
            User target = accounts.toggleStatus(id, auth.getName());
            redirectAttributes.addFlashAttribute("successMessage",
                    (Boolean.TRUE.equals(target.getStatus()) ? "Đã mở khóa" : "Đã khóa") + " tài khoản " + target.getUsername() + "!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }
}
