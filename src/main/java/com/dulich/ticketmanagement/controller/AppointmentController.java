package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.dto.AppointmentBookingDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.service.AppointmentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final BookingAccess bookingAccess;

    public AppointmentController(AppointmentService appointmentService, BookingAccess bookingAccess) {
        this.appointmentService = appointmentService;
        this.bookingAccess = bookingAccess;
    }

    @InitBinder("appointment")
    void bindAppointmentFields(WebDataBinder binder) {
        binder.setAllowedFields("bookingCode", "customerName", "phone", "email", "preferredDate", "transportType", "notes");
    }

    @GetMapping({"/appointments/schedule", "/appointments/new", "/consultations/schedule", "/consultations/new", "/consultations/book"})
    public String showAppointmentForm(@RequestParam(required = false) String bookingCode,
                                      @RequestParam(required = false) String phone,
                                      HttpSession session, Model model) {
        Appointment appointment = new Appointment();
        if (hasBookingCode(bookingCode)) {
            appointment.setBookingCode(bookingCode.trim());
            findAuthorizedReservation(appointment, phone, session, model);
        }

        model.addAttribute("appointment", appointment);
        return showForm(model);
    }

    @GetMapping("/appointments/availability")
    @ResponseBody
    public ResponseEntity<AppointmentService.Availability> availableTimes(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String bookingCode, HttpSession session) {
        Reservation reservation = null;
        if (hasBookingCode(bookingCode)) {
            try {
                reservation = appointmentService.findByBookingCode(bookingCode.trim());
                if (!bookingAccess.allows(reservation, null, session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            } catch (ResourceNotFoundException ex) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        return ResponseEntity.ok(appointmentService.availableSlots(date, reservation));
    }

    @PostMapping({"/appointments/schedule", "/appointments", "/consultations/schedule", "/consultations"})
    public String registerAppointment(@Valid @ModelAttribute("appointment") AppointmentBookingDto form,
                                      BindingResult bindingResult, HttpServletRequest request,
                                      HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        Appointment appointment=form.toEntity();
        boolean linked = hasBookingCode(appointment.getBookingCode());
        Reservation reservation = linked ? findAuthorizedReservation(appointment, appointment.getPhone(), session, model) : null;
        if (bindingResult.hasErrors() || (linked && reservation == null)) {
            return showForm(model);
        }

        try {
            String code;
            if (linked) {
                Reservation updated = appointmentService.scheduleConsultation(reservation.getBookingCode(),
                        appointment.getPreferredDate(), appointment.getNotes());
                code = updated.getBookingCode();
            } else {
                Appointment saved = appointmentService.scheduleStandalone(appointment);
                code = saved.getAppointmentCode();
                session.setAttribute("AUTH_APPOINTMENT_" + code, true);
            }
            request.setAttribute(View.RESPONSE_STATUS_ATTRIBUTE, HttpStatus.SEE_OTHER);
            redirectAttributes.addAttribute("code", code);
            return "redirect:/appointments/success";
        } catch (BusinessException | ResourceNotFoundException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return showForm(model);
        }
    }

    @GetMapping({"/appointments/success", "/consultations/success"})
    public String showAppointmentSuccess(@RequestParam("code") String code,
                                         @RequestParam(required = false) String phone,
                                         HttpSession session, Model model,
                                         RedirectAttributes redirectAttributes) {
        Appointment appointment;
        if (code.startsWith("APPT-")) {
            if (!Boolean.TRUE.equals(session.getAttribute("AUTH_APPOINTMENT_" + code))) {
                redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng xem xác nhận lịch hẹn trong phiên đã đặt lịch.");
                return "redirect:/appointments/schedule";
            }
            appointment = appointmentService.findStandaloneByCode(code);
        } else {
            Reservation reservation = appointmentService.findByBookingCode(code);
            if (!bookingAccess.allows(reservation, phone, session)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng xác thực đơn vé để xem lịch hẹn.");
                redirectAttributes.addAttribute("code", code);
                return "redirect:/my-bookings/lookup";
            }
            if (!Boolean.TRUE.equals(reservation.getHasConsultation())) {
                redirectAttributes.addAttribute("bookingCode", code);
                return "redirect:/appointments/schedule";
            }
            appointment = Appointment.fromReservation(reservation);
        }
        model.addAttribute("appointment", appointment);
        return "appointment/appointment_success";
    }

    @GetMapping({"/appointments", "/consultations"})
    public String listAppointments(@RequestParam(required = false) String phone, Authentication authentication, Model model) {
        model.addAttribute("appointments", phone == null || phone.isBlank()
                ? appointmentService.findAll() : appointmentService.findByPhone(phone.trim()));
        if (isInternalStaff(authentication)) {
            model.addAttribute("standaloneAppointments", appointmentService.findStandalone(phone));
        }
        model.addAttribute("searchPhone", phone);
        return "appointment/appointment_list";
    }

    private String showForm(Model model) {
        model.addAttribute("transportTypes", TransportType.values());
        return "appointment/appointment_form";
    }

    private boolean hasBookingCode(String code) {
        return code != null && !code.isBlank();
    }

    private Reservation findAuthorizedReservation(Appointment form, String phone, HttpSession session, Model model) {
        try {
            Reservation reservation = appointmentService.findByBookingCode(form.getBookingCode().trim());
            if (bookingAccess.allows(reservation, phone, session)) {
                form.setBookingCode(reservation.getBookingCode());
                model.addAttribute("reservation", reservation);
                return reservation;
            }
        } catch (ResourceNotFoundException ignored) {
            // Use the same response for an unknown booking and an unauthorized booking.
        }
        model.addAttribute("errorMessage", "Vui lòng kiểm tra mã đơn và số điện thoại đã dùng khi đặt vé.");
        return null;
    }

    private boolean isInternalStaff(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(
                        role -> role.getAuthority().equals("ROLE_ADMIN") || role.getAuthority().equals("ROLE_OPERATOR"));
    }
}
