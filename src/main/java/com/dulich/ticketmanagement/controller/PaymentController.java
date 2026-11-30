package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.PaymentRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.service.PaymentService;
import com.dulich.ticketmanagement.service.ReservationService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

/**
 * Trạm điều phối thanh toán giao dịch (PaymentController)
 * Thực thi Workflow 3 (Payment & State Machine Lifecycle) theo đặc tả của Giảng viên.
 */
@Controller
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final ReservationService reservationService;
    private final BookingAccess bookingAccess;

    @Autowired
    public PaymentController(PaymentService paymentService,
                             ReservationService reservationService,
                             BookingAccess bookingAccess) {
        this.paymentService = paymentService;
        this.reservationService = reservationService;
        this.bookingAccess = bookingAccess;
    }

    // TIẾP NHẬN XỬ LÝ THANH TOÁN (POST /payments/process) & MÔ HÌNH PRG
    @PostMapping("/process")
    public RedirectView processPayment(@Valid @ModelAttribute("paymentRequest") PaymentRequestDto paymentRequest,
                                 BindingResult bindingResult,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Thông tin thanh toán không hợp lệ!");
            return redirect("/my-bookings/lookup");
        }

        Reservation reservation;
        try {
            reservation = reservationService.getByBookingCode(paymentRequest.getBookingCode());
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return redirect("/my-bookings/lookup");
        }

        // Kiểm tra phân quyền truy cập và thanh toán (chặn IDOR exploit)
        if (!bookingAccess.allows(reservation, paymentRequest.getCustomerPhone(), session)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Quý khách không có quyền thực hiện thanh toán cho đơn đặt vé này!");
            return redirect("/my-bookings/lookup");
        }

        try {
            TransDetail payment = paymentService.processPayment(paymentRequest);
            session.setAttribute("AUTH_BOOKING_" + reservation.getBookingCode(), true);
            if (payment.getPaymentStatus() == PaymentStatus.FAILED) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Thanh toán mô phỏng thất bại. Đơn đã hủy, ghế đã được trả về kho. Mã giao dịch " + payment.getPaymentCode() + ".");
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Mô phỏng thanh toán thành công qua " + payment.getPaymentMethodLabel()
                                + ". Mã giao dịch: " + payment.getPaymentCode() + ". Vé điện tử và mã QR đã được phát hành.");
            }
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return redirect("/reservations/" + reservation.getBookingCode());
    }

    private static RedirectView redirect(String url) {
        RedirectView view = new RedirectView(url, true);
        view.setStatusCode(HttpStatus.SEE_OTHER);
        view.setExposeModelAttributes(false);
        return view;
    }
}
