package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.dto.HeldSeatChangeRequest;
import com.dulich.ticketmanagement.dto.DraftTripChoiceRequest;
import com.dulich.ticketmanagement.dto.HeldTripChangeRequest;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.service.AppointmentService;
import com.dulich.ticketmanagement.service.BookingActions;
import com.dulich.ticketmanagement.service.BookingDiscount;
import com.dulich.ticketmanagement.service.BookingPageService;
import com.dulich.ticketmanagement.service.HeldSeatChangeService;
import com.dulich.ticketmanagement.service.DraftTripChangeService;
import com.dulich.ticketmanagement.service.PassengerParty;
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
    private final HeldSeatChangeService heldSeats;
    private final DraftTripChangeService draftTrips;

    public ReservationController(ReservationService reservationService, BookingAccess bookingAccess,
                                 AppointmentService appointmentService, BookingPageService bookingPages,
                                 HeldSeatChangeService heldSeats, DraftTripChangeService draftTrips) {
        this.reservationService = reservationService;
        this.bookingAccess = bookingAccess;
        this.appointmentService = appointmentService;
        this.bookingPages = bookingPages;
        this.heldSeats = heldSeats;
        this.draftTrips = draftTrips;
    }

    @GetMapping("/return")
    public String chooseReturn(@RequestParam(required = false) Long ticketId,
                               @RequestParam(required = false) Long tripId, @RequestParam(required = false) String seatClass,
                               @RequestParam LocalDate returnDate,
                               @RequestParam(defaultValue = "1") int passengers, Model model) {
        var outbound = bookingPages.selectedFare(ticketId, tripId, seatClass);
        var page = bookingPages.returnChoices(outbound.getId(), returnDate, passengers);
        model.addAttribute("outbound", page.outbound());
        model.addAttribute("choices", page.choices());
        model.addAttribute("returnCards", bookingPages.returnCards(page, passengers));
        model.addAttribute("outboundTripId", tripId);
        model.addAttribute("returnDate", returnDate);
        model.addAttribute("passengers", passengers);
        return "reservation/return_trip";
    }

    @GetMapping("/book")
    public String showBookingForm(@RequestParam(required = false) Long ticketId,
                                  @RequestParam(required = false) Long tripId, @RequestParam(required = false) String seatClass,
                                  @RequestParam(value = "passengers", defaultValue = "1") int passengerCount,
                                  @RequestParam(required = false) Long returnTicketId,
                                  @RequestParam(required = false) Long returnTripId, @RequestParam(required = false) String returnSeatClass,
                                  @RequestParam(required = false) LocalDate returnDate,
                                  Model model) {
        var outbound = bookingPages.selectedFare(ticketId, tripId, seatClass);
        var inbound = returnTicketId != null || returnTripId != null || returnSeatClass != null
                ? bookingPages.selectedFare(returnTicketId, returnTripId, returnSeatClass) : null;
        ReservationRequestDto request = bookingPages.newRequest(outbound.getId(), passengerCount,
                inbound == null ? null : inbound.getId(), returnDate,
                bookingAccess.currentUser());
        request.setTripId(tripId);
        request.setReturnTripId(returnTripId);
        request.setReturnSeatClass(inbound == null ? null : inbound.getSeatClass());
        return renderForm(request, model, true);
    }

    private String renderForm(ReservationRequestDto request, Model model, boolean initial) {
        var form = bookingPages.form(request, initial);
        model.addAttribute("ticket", form.outbound());
        model.addAttribute("fares", form.fares());
        model.addAttribute("legs", form.legs());
        model.addAttribute("automaticForSingle", form.automaticForSingle());
        model.addAttribute("includedBaggage", form.includedBaggage());
        model.addAttribute("seatPrices", form.seatPrices());
        model.addAttribute("automaticPrices", form.automaticPrices());
        model.addAttribute("bookingToday", LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        model.addAttribute("titles", com.dulich.ticketmanagement.entity.enums.PassengerTitle.values());
        model.addAttribute("baggagePrices", java.util.Map.of(0, com.dulich.ticketmanagement.service.BookingFare.baggageFee(0),
                20, com.dulich.ticketmanagement.service.BookingFare.baggageFee(20), 30, com.dulich.ticketmanagement.service.BookingFare.baggageFee(30)));
        model.addAttribute("enoughSeats", form.enoughSeats());
        model.addAttribute("maxPassengers", PassengerParty.MAX_PASSENGERS);
        model.addAttribute("maxInfants", PassengerParty.MAX_INFANTS);
        model.addAttribute("roundTripDiscount", BookingDiscount.ROUND_TRIP_RATE);
        model.addAttribute("groupDiscount", BookingDiscount.GROUP_RATE);
        model.addAttribute("groupMinimumSeats", BookingDiscount.GROUP_MINIMUM_SEATS);
        model.addAttribute("bookingRequest", request);
        model.addAttribute("passengerTypes", form.passengerTypes());
        model.addAttribute("minimumSoloAge", PassengerParty.minimumSoloAge(form.outbound().getTransportType()));
        model.addAttribute("soloAgeMessage", PassengerParty.soloAgeMessage(form.outbound().getTransportType()));
        return "reservation/booking_form";
    }

    @PostMapping("/seat-alternatives")
    public String draftAlternatives(@ModelAttribute("bookingRequest") ReservationRequestDto booking, BindingResult binding,
                                    @ModelAttribute DraftTripChoiceRequest choice, BindingResult choiceBinding, Model model) {
        if (booking.getTicketId() == null) throw new BusinessException("Vui lòng chọn chuyến đi.");
        if (binding.hasErrors() || choiceBinding.hasErrors()) return renderForm(booking, model, false);
        model.addAttribute("tripChoice", choice);
        try {
            var choices = draftTrips.alternatives(booking, choice);
            if (choice.replacementTripId() != null || choice.replacementFare() != null) {
                var selected = choice.replacementTripId() != null
                        ? choices.trips().stream().filter(plan -> choice.replacementTripId().equals(plan.trip().getTrip().getId())).findFirst()
                        : choices.fares().stream().map(DraftTripChangeService.FareChoice::plan)
                                .filter(plan -> choice.replacementFare().equals(plan.trip().getSeatClass())).findFirst();
                if (selected.isPresent()) {
                    draftTrips.apply(booking, choice.tripLeg() == 1, selected.get());
                    model.addAttribute("tripChanged", true);
                    model.addAttribute("fareAlternativeApplied", choice.replacementFare() != null);
                } else {
                    model.addAttribute("errorMessage", "Phương án thay thế vừa thay đổi. Vui lòng chọn lại.");
                }
            }
            model.addAttribute("tripAlternatives", choices.trips());
            model.addAttribute("fareAlternatives", choices.fares());
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
        }
        return renderForm(booking, model, false);
    }

    // 2. TIẾP NHẬN FORM ĐẶT GIỮ CHỖ & MÔ HÌNH PRG (POST /reservations/book)
    @PostMapping("/book")
    public ModelAndView createBooking(@Valid @ModelAttribute("bookingRequest") ReservationRequestDto bookingRequest,
                                BindingResult bindingResult,
                                @RequestParam("requestKey") String requestKey,
                                HttpSession session,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bookingRequest.getTicketId() == null) throw new BusinessException("Vui lòng chọn chuyến đi.");
        if (bindingResult.hasErrors()) {
            return new ModelAndView(renderForm(bookingRequest, model, false));
        }

        try {
            User currentUser = bookingAccess.currentUser();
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
            if (ex instanceof com.dulich.ticketmanagement.exception.BookingQuoteChangedException) {
                model.addAttribute("fareChanged", true);
            }
            return new ModelAndView(renderForm(bookingRequest, model, false));
        }
    }

    // 3. XEM CHI TIẾT ĐƠN VÉ & ĐỒNG HỒ ĐẾM NGƯỢC (GET /reservations/{code})
    @GetMapping({"/{code}", "/{code}/payment-step"})
    public String viewReservationDetail(@PathVariable("code") String bookingCode,
                                        @RequestParam(value = "phone", required = false) String phone,
                                        @RequestParam(defaultValue = "false") boolean print,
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
                    "Vui lòng đăng nhập đúng tài khoản đã đặt vé. Đơn vãng lai tra cứu bằng mã đơn và số điện thoại.");
            return "redirect:/my-bookings/lookup?code=" + bookingCode;
        }

        model.addAttribute("reservation", reservation);
        LocalDateTime paymentDeadline = reservation.getPaymentDeadline();
        model.addAttribute("expiresAtMillis", paymentDeadline == null ? 0L :
                paymentDeadline.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
        LocalDateTime now = LocalDateTime.now();
        Authentication viewer = SecurityContextHolder.getContext().getAuthentication();
        boolean customer = viewer != null && viewer.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TRAVELER") || authority.getAuthority().equals("ROLE_AGENT"));
        var actions = BookingActions.forOrder(reservation, customer, now);
        model.addAttribute("canCancel", actions.cancel());
        model.addAttribute("canExchangeOut", actions.exchangeOutbound());
        model.addAttribute("canExchangeReturn", actions.exchangeReturn());
        if (reservation.getStatus() == ReservationStatus.CREATED) {
            var review = bookingPages.paymentReview(reservation);
            model.addAttribute("paymentReview", review);
            model.addAttribute("canPayHold", review.hasTickets() && actions.cancel());
            model.addAttribute("canChangeHeldSeat", customer && review.hasTickets() && actions.cancel());
        } else if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            model.addAttribute("issuedLegs", bookingPages.issuedLegs(reservation));
            model.addAttribute("hasIssuedTickets", actions.print());
            model.addAttribute("printTicketsOnLoad", print && actions.print());
        }
        model.addAttribute("paymentMethods", PaymentMethod.values());

        return "reservation/booking_detail";
    }

    @GetMapping("/{code}/seat-change")
    public String chooseHeldSeat(@PathVariable String code, @RequestParam long ticketId, HttpSession session,
                                 Model model, RedirectAttributes flash) {
        try {
            Reservation reservation = reservationService.getByBookingCode(code);
            if (!bookingAccess.allows(reservation, null, session)) return "redirect:/my-bookings";
            model.addAttribute("change", heldSeats.options(reservation, ticketId));
            model.addAttribute("reservation", reservation);
            return "reservation/seat_change";
        } catch (ResourceNotFoundException ex) {
            return "redirect:/my-bookings";
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/reservations/" + code + "/payment-step";
        }
    }

    @PostMapping("/{code}/seat-change")
    public RedirectView changeHeldSeat(@PathVariable String code, @Valid @ModelAttribute HeldSeatChangeRequest request,
                                       BindingResult binding, HttpSession session, RedirectAttributes flash) {
        try {
            Reservation reservation = reservationService.getByBookingCode(code);
            if (!bookingAccess.allows(reservation, null, session)) return seeOther("/my-bookings");
            if (binding.hasErrors()) {
                flash.addFlashAttribute("errorMessage", "Thông tin chỗ cần đổi chưa hợp lệ. Vui lòng chọn lại.");
                return seeOther("/reservations/" + code + "/payment-step#checkout-payment");
            }
            heldSeats.change(code, request);
            flash.addFlashAttribute("successMessage", "Đã đổi chỗ và cập nhật tổng tiền.");
            return seeOther("/reservations/" + code + "/payment-step#checkout-payment");
        } catch (ResourceNotFoundException ex) {
            return seeOther("/my-bookings");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/reservations/" + code + "/seat-change?ticketId=" + request.ticketId());
        }
    }

    @PostMapping("/{code}/seat-change-trip")
    public RedirectView changeHeldTrip(@PathVariable String code, @Valid @ModelAttribute HeldTripChangeRequest request,
                                       BindingResult binding, HttpSession session, RedirectAttributes flash) {
        try {
            Reservation reservation = reservationService.getByBookingCode(code);
            if (!bookingAccess.allows(reservation, null, session)) return seeOther("/my-bookings");
            if (binding.hasErrors()) {
                flash.addFlashAttribute("errorMessage", "Vui lòng chọn lại chuyến thay thế.");
                return seeOther("/reservations/" + code + "/payment-step#checkout-payment");
            }
            heldSeats.changeTrip(code, request);
            flash.addFlashAttribute("successMessage", request.replacementFare() == null
                    ? "Đã đổi chuyến của chiều đã chọn và cập nhật tổng tiền."
                    : "Đã đổi hạng vé của chiều đã chọn và cập nhật tổng tiền.");
            return seeOther("/reservations/" + code + "/payment-step#checkout-payment");
        } catch (ResourceNotFoundException ex) {
            return seeOther("/my-bookings");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/reservations/" + code + "/seat-change?ticketId=" + request.ticketId() + "#held-trip-alternatives");
        }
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
            model.addAttribute("exchange", reservationService.exchangeOptions(code, returning));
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
                                        @RequestParam(required = false) String quoteVersion,
                                        HttpSession session, RedirectAttributes flash) {
        try {
            Reservation reservation = reservationService.getByBookingCode(code);
            if (!bookingAccess.allows(reservation, null, session)) {
                return seeOther("/my-bookings");
            }
            var quote = reservationService.exchangeTickets(code, returning, replacementId, previousSeatId, quotedAdjustment, quoteVersion);
            flash.addFlashAttribute("successMessage", quote.holding()
                    ? "Đã chuyển chỗ giữ sang chuyến đi mới và cập nhật tổng tiền."
                    : "Đã đổi vé. Mã QR mới đã được phát hành.");
            return seeOther("/reservations/" + code + (quote.holding() ? "/payment-step" : ""));
        } catch (BusinessException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/reservations/" + code + "/exchange?returning=" + returning + "&replacementId=" + replacementId + "#exchange-quote");
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            return seeOther("/my-bookings");
        }
    }

    private RedirectView seeOther(String path) {
        RedirectView redirect = new RedirectView(path, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        return redirect;
    }

    @GetMapping("/{code}/cancel")
    public String reviewCancellation(@PathVariable("code") String bookingCode,
                                     @RequestParam(required = false) String phone,
                                     @RequestParam(required = false) Long ticketId,
                                     HttpSession session, Model model, RedirectAttributes flash) {
        Reservation reservation;
        try {
            reservation = reservationService.getByBookingCode(bookingCode);
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/my-bookings/lookup";
        }
        if (!bookingAccess.allows(reservation, phone, session)) {
            flash.addFlashAttribute("errorMessage", "Vui lòng xác minh quyền truy cập đơn vé.");
            return "redirect:/my-bookings/lookup?code=" + bookingCode;
        }
        var actions = BookingActions.forOrder(reservation, true, LocalDateTime.now());
        model.addAttribute("reservation", reservation);
        model.addAttribute("quote", reservationService.quoteCancellation(reservation));
        model.addAttribute("canExchangeOut", actions.exchangeOutbound());
        model.addAttribute("cancellableTickets", BookingActions.cancellationGroups(reservation, LocalDateTime.now()).keySet());
        if (ticketId != null) {
            try {
                model.addAttribute("ticketQuote", reservationService.quoteTicketCancellation(reservation, ticketId));
            } catch (BusinessException ex) {
                flash.addFlashAttribute("errorMessage", ex.getMessage());
                return "redirect:/reservations/" + bookingCode + "/cancel";
            }
        }
        return "reservation/cancellation_review";
    }

    @PostMapping("/{code}/cancel")
    public RedirectView cancelReservation(@PathVariable("code") String bookingCode,
                                    @RequestParam(value = "phone", required = false) String phone,
                                    @RequestParam(value = "reason", required = false) String reason,
                                    @RequestParam(required = false) String quoteVersion,
                                    @RequestParam(required = false) Long ticketId,
                                    HttpSession session,
                                    RedirectAttributes redirectAttributes) {
        Reservation reservation;
        try {
            reservation = reservationService.getByBookingCode(bookingCode);
        } catch (com.dulich.ticketmanagement.exception.ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/my-bookings/lookup");
        }

        // Kiểm tra quyền sở hữu trước khi thực hiện hủy đơn
        if (!bookingAccess.allows(reservation, phone, session)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Quý khách không có quyền hủy đơn đặt vé này!");
            return seeOther("/my-bookings/lookup?code=" + bookingCode);
        }

        if (quoteVersion == null || quoteVersion.isBlank()) {
            return seeOther("/reservations/" + bookingCode + "/cancel" + (ticketId == null ? "" : "?ticketId=" + ticketId));
        }
        try {
            if (ticketId != null) {
                boolean pending = reservationService.cancelTicket(bookingCode, ticketId, quoteVersion, reason);
                redirectAttributes.addFlashAttribute("successMessage", pending
                        ? "Đã gửi yêu cầu hủy. Vé vẫn còn hiệu lực trong lúc chờ quản trị viên duyệt."
                        : "Đã hủy các vé đã xác nhận. Tổng tiền tính theo các vé còn lại.");
            } else {
                Reservation cancelled = reservationService.cancelReservation(bookingCode, reason, quoteVersion);
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã hủy thành công đơn vé: " + cancelled.getBookingCode());
            }
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return seeOther("/reservations/" + bookingCode + "/cancel" + (ticketId == null ? "" : "?ticketId=" + ticketId));
        }
        return seeOther("/reservations/" + bookingCode);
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
            Reservation scheduled = appointmentService.scheduleConsultation(bookingCode, consultationDate, notes);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã ghi nhận lịch hẹn tư vấn. Mã lịch hẹn " + scheduled.getConsultationCode() + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return seeOther("/reservations/" + reservation.getBookingCode());
    }
}
