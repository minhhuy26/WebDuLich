package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.service.AppointmentService;
import com.dulich.ticketmanagement.service.BookingPageService;
import com.dulich.ticketmanagement.service.ReservationService;
import java.time.LocalDate;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import java.time.LocalDateTime;

/**
 * Trạm điều phối đặt chỗ vé du lịch (ReservationController)
 * Tuân thủ mô hình POST/Redirect/GET (PRG Pattern) theo đúng Workflow 1 của Giảng viên.
 */
@Controller
@RequestMapping("/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final BookingAccess bookingAccess;
    private final AppointmentService appointmentService;
    private final BookingPageService bookingPages;

    public ReservationController(ReservationService reservationService, BookingAccess bookingAccess,
                                 AppointmentService appointmentService, BookingPageService bookingPages) {
        this.reservationService = reservationService;
        this.bookingAccess = bookingAccess;
        this.appointmentService = appointmentService;
        this.bookingPages = bookingPages;
    }

    @GetMapping("/return")
    public String chooseReturn(@RequestParam Long ticketId, @RequestParam LocalDate returnDate,
                               @RequestParam(defaultValue = "1") int passengers, Model model) {
        var page = bookingPages.returnChoices(ticketId, returnDate, passengers);
        model.addAttribute("outbound", page.outbound());
        model.addAttribute("choices", page.choices());
        model.addAttribute("returnDate", returnDate);
        model.addAttribute("passengers", passengers);
        return "reservation/return_trip";
    }

    @GetMapping("/book")
    public String showBookingForm(@RequestParam("ticketId") Long ticketId,
                                  @RequestParam(value = "passengers", defaultValue = "1") int passengerCount,
                                  @RequestParam(required = false) Long returnTicketId,
                                  @RequestParam(required = false) LocalDate returnDate,
                                  Model model) {
        ReservationRequestDto request = bookingPages.newRequest(ticketId, passengerCount, returnTicketId, returnDate,
                bookingAccess.currentUser());
        return renderForm(request, model, true);
    }

    private String renderForm(ReservationRequestDto request, Model model, boolean initial) {
        var form = bookingPages.form(request, initial);
        model.addAttribute("ticket", form.outbound());
        model.addAttribute("fares", form.fares());
        model.addAttribute("legs", form.legs());
        model.addAttribute("seatPrices", form.seatPrices());
        model.addAttribute("enoughSeats", form.enoughSeats());
        model.addAttribute("bookingRequest", request);
        model.addAttribute("passengerTypes", form.passengerTypes());
        return "reservation/booking_form";
    }

    // 2. TIẾP NHẬN FORM ĐẶT GIỮ CHỖ & MÔ HÌNH PRG (POST /reservations/book)
    @PostMapping("/book")
    public ModelAndView createBooking(@Valid @ModelAttribute("bookingRequest") ReservationRequestDto bookingRequest,
                                BindingResult bindingResult,
                                HttpSession session,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bookingRequest.getTicketId() == null) throw new BusinessException("Vui lòng chọn chuyến đi.");
        if (bindingResult.hasErrors()) {
            return new ModelAndView(renderForm(bookingRequest, model, false));
        }

        try {
            User currentUser = bookingAccess.currentUser();
            if (currentUser == null) {
                return new ModelAndView("redirect:/login");
            }
            Reservation reservation = reservationService.createHoldReservation(bookingRequest, currentUser);

            // Cho phép session xem đơn vé
            session.setAttribute("AUTH_BOOKING_" + reservation.getBookingCode(), true);

            redirectAttributes.addFlashAttribute("successMessage",
                    "Giữ chỗ thành công mã đơn " + reservation.getBookingCode() + ". Vui lòng thanh toán trước thời hạn hiển thị.");

            RedirectView paymentStep = new RedirectView(
                    "/reservations/" + reservation.getBookingCode() + "/payment-step", true);
            paymentStep.setStatusCode(HttpStatus.SEE_OTHER);
            return new ModelAndView(paymentStep);
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return new ModelAndView(renderForm(bookingRequest, model, false));
        }
    }

    // 3. XEM CHI TIẾT ĐƠN VÉ & ĐỒNG HỒ ĐẾM NGƯỢC (GET /reservations/{code})
    @GetMapping({"/{code}", "/{code}/payment-step"})
    public String viewReservationDetail(@PathVariable("code") String bookingCode,
                                        @RequestParam(value = "phone", required = false) String phone,
                                        HttpSession session,
                                        Model model,
                                        RedirectAttributes redirectAttributes) {
        Reservation reservation;
        try {
            reservation = reservationService.getByBookingCode(bookingCode);
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/my-bookings/lookup";
        }

        // Kiểm tra quyền sở hữu đơn đặt vé (Chặn lỗ hổng IDOR / Truy cập trái phép)
        if (!bookingAccess.allows(reservation, phone, session)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Vui lòng đăng nhập đúng tài khoản đã đặt vé. Đơn vãng lai cũ tra cứu bằng mã đơn và số điện thoại.");
            return "redirect:/my-bookings/lookup?code=" + bookingCode;
        }

        bookingPages.renderLegacyTicketQrCodes(reservation);

        model.addAttribute("reservation", reservation);
        LocalDateTime paymentDeadline = reservation.getPaymentDeadline();
        model.addAttribute("expiresAtMillis", paymentDeadline == null ? 0L :
                paymentDeadline.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
        LocalDateTime now = LocalDateTime.now();
        model.addAttribute("now", now);
        Authentication viewer = SecurityContextHolder.getContext().getAuthentication();
        boolean customer = viewer != null && viewer.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TRAVELER") || authority.getAuthority().equals("ROLE_AGENT"));
        var exchanges = bookingPages.exchangeAvailability(reservation, customer, now);
        model.addAttribute("canExchangeOut", exchanges.outbound());
        model.addAttribute("canExchangeReturn", exchanges.returning());
        model.addAttribute("paymentMethods", PaymentMethod.values());

        return "reservation/booking_detail";
    }

    @GetMapping("/{code}/exchange")
    public String showExchange(@PathVariable("code") String code,
                               @RequestParam(defaultValue = "false") boolean returning,
                               @RequestParam(required = false) Long replacementId, Model model,
                               HttpSession session, RedirectAttributes flash) {
        try {
            Reservation reservation = reservationService.getByBookingCode(code);
            if (!bookingAccess.allows(reservation, null, session)) {
                return "redirect:/my-bookings";
            }
            model.addAttribute("reservation", reservation);
            model.addAttribute("returning", returning);
            model.addAttribute("choices", reservationService.exchangeOptions(code, returning));
            if (replacementId != null) {
                try {
                    model.addAttribute("quote", reservationService.quoteExchange(code, returning, replacementId));
                } catch (BusinessException ex) {
                    model.addAttribute("errorMessage", ex.getMessage());
                }
            }
            return "reservation/exchange";
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/reservations/" + code;
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            return "redirect:/my-bookings";
        }
    }

    @PostMapping("/{code}/exchange")
    public RedirectView exchangeTickets(@PathVariable("code") String code,
                                        @RequestParam boolean returning, @RequestParam long replacementId,
                                        @RequestParam long previousSeatId, @RequestParam java.math.BigDecimal quotedAdjustment,
                                        HttpSession session, RedirectAttributes flash) {
        try {
            Reservation reservation = reservationService.getByBookingCode(code);
            if (!bookingAccess.allows(reservation, null, session)) {
                return seeOther("/my-bookings");
            }
            reservationService.exchangeTickets(code, returning, replacementId, previousSeatId, quotedAdjustment);
            flash.addFlashAttribute("successMessage", "Đã đổi vé. Mã QR mới đã được phát hành.");
            return seeOther("/reservations/" + code);
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/reservations/" + code + "/exchange?returning=" + returning + "&replacementId=" + replacementId);
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            return seeOther("/my-bookings");
        }
    }

    private RedirectView seeOther(String path) {
        RedirectView redirect = new RedirectView(path, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        return redirect;
    }

    // 4. HỦY ĐƠN ĐẶT CHỖ (POST /reservations/{code}/cancel)
    @PostMapping("/{code}/cancel")
    public String cancelReservation(@PathVariable("code") String bookingCode,
                                    @RequestParam(value = "phone", required = false) String phone,
                                    @RequestParam(value = "reason", required = false) String reason,
                                    HttpSession session,
                                    RedirectAttributes redirectAttributes) {
        Reservation reservation;
        try {
            reservation = reservationService.getByBookingCode(bookingCode);
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/my-bookings/lookup";
        }

        // Kiểm tra quyền sở hữu trước khi thực hiện hủy đơn
        if (!bookingAccess.allows(reservation, phone, session)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Quý khách không có quyền hủy đơn đặt vé này!");
            return "redirect:/my-bookings/lookup?code=" + bookingCode;
        }

        try {
            Reservation cancelled = reservationService.cancelReservation(bookingCode, reason);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã hủy thành công đơn vé: " + cancelled.getBookingCode());
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/reservations/" + bookingCode;
    }

    // 5. ĐĂNG KÝ HẸN TƯ VẤN CHO CHUYẾN ĐI (CHỈ XUẤT HIỆN SAU KHI ĐẶT VÉ XONG)
    @PostMapping("/{code}/consultation")
    public RedirectView bookConsultationForReservation(@PathVariable("code") String bookingCode,
                                                 @RequestParam(value = "phone", required = false) String phone,
                                                 @RequestParam("consultationDate") @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime consultationDate,
                                                 @RequestParam(value = "notes", required = false) String notes,
                                                 HttpSession session,
                                                 RedirectAttributes redirectAttributes) {
        Reservation reservation;
        try {
            reservation = reservationService.getByBookingCode(bookingCode);
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/my-bookings/lookup");
        }

        if (!bookingAccess.allows(reservation, phone, session)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Quý khách không có quyền đăng ký lịch hẹn tư vấn cho đơn đặt vé này!");
            redirectAttributes.addAttribute("code", reservation.getBookingCode());
            return seeOther("/my-bookings/lookup");
        }

        try {
            appointmentService.scheduleConsultation(bookingCode, consultationDate, notes);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đăng ký lịch hẹn tư vấn chuyến đi thành công! Chuyên viên VietTravel Hub sẽ liên hệ hỗ trợ bạn.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return seeOther("/reservations/" + reservation.getBookingCode());
    }
}
