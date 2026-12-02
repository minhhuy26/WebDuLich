package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.service.AppointmentService;
import com.dulich.ticketmanagement.service.FareAvailability;
import com.dulich.ticketmanagement.service.ReservationService;
import com.dulich.ticketmanagement.service.TicketCatalogService;
import com.dulich.ticketmanagement.service.TripInventory;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import java.time.LocalDate;
import java.util.Map;
import java.util.LinkedHashMap;
import java.math.BigDecimal;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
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
import java.util.ArrayList;
import java.util.List;

/**
 * Trạm điều phối đặt chỗ vé du lịch (ReservationController)
 * Tuân thủ mô hình POST/Redirect/GET (PRG Pattern) theo đúng Workflow 1 của Giảng viên.
 */
@Controller
@RequestMapping("/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final TicketCatalogService ticketCatalogService;
    private final BookingAccess bookingAccess;
    private final ReservationRepository reservationRepository;
    private final com.dulich.ticketmanagement.service.QrCodeService qrCodeService;
    private final AppointmentService appointmentService;
    private final TicketStrategyFactory strategies;
    private final FareAvailability fareAvailability;

    @Autowired
    public ReservationController(ReservationService reservationService,
                                 TicketCatalogService ticketCatalogService,
                                 BookingAccess bookingAccess, ReservationRepository reservationRepository,
                                 com.dulich.ticketmanagement.service.QrCodeService qrCodeService,
                                 AppointmentService appointmentService, TicketStrategyFactory strategies,
                                 FareAvailability fareAvailability) {
        this.reservationService = reservationService;
        this.ticketCatalogService = ticketCatalogService;
        this.bookingAccess = bookingAccess;
        this.reservationRepository = reservationRepository;
        this.qrCodeService = qrCodeService;
        this.appointmentService = appointmentService;
        this.strategies = strategies;
        this.fareAvailability = fareAvailability;
    }

    // 1. HIỂN THỊ FORM ĐẶT VÉ (GET)
    @GetMapping("/return")
    public String chooseReturn(@RequestParam Long ticketId, @RequestParam LocalDate returnDate,
                               @RequestParam(defaultValue = "1") int passengers, Model model) {
        TripInventory.checkPartySize(passengers);
        Ticket outbound = ticketCatalogService.getTicketById(ticketId);
        List<Ticket> choices = ticketCatalogService.getAvailableTicketsByType(outbound.getTransportType()).stream()
                .filter(t -> TripInventory.isReturn(outbound, t, returnDate))
                .sorted(java.util.Comparator.comparing(Ticket::getEffectiveDepartureTime))
                .toList();
        model.addAttribute("outbound", outbound);
        model.addAttribute("choices", fareAvailability.availableFares(choices, passengers));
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
        TripInventory.checkPartySize(passengerCount);
        Ticket ticket = ticketCatalogService.getTicketById(ticketId);

        ReservationRequestDto requestDto = new ReservationRequestDto();
        requestDto.setTicketId(ticket.getId());
        requestDto.setRoundTrip(returnTicketId != null);
        requestDto.setReturnTicketId(returnTicketId);
        requestDto.setReturnDate(returnDate);
        requestDto.setTransportType(ticket.getTransportType());
        requestDto.setVehicleCode(ticket.getVehicleCode());
        requestDto.setVehicleName(ticket.getVehicleName());
        requestDto.setDeparturePlace(ticket.getDeparturePlace());
        requestDto.setArrivalPlace(ticket.getArrivalPlace());
        requestDto.setDepartureDate(ticket.getEffectiveDepartureTime().toLocalDate());
        requestDto.setSeatClass(ticket.getSeatClass());

        User currentUser = bookingAccess.currentUser();
        if (currentUser != null) {
            requestDto.setCustomerName(currentUser.getFullName());
            requestDto.setCustomerEmail(currentUser.getEmail());
            requestDto.setCustomerPhone(currentUser.getPhone());
        }

        List<PassengerDto> pList = new ArrayList<>();
        for (int i = 0; i < Math.max(1, passengerCount); i++) {
            PassengerDto p = new PassengerDto();
            if (i == 0 && currentUser != null) {
                p.setFullName(currentUser.getFullName());
            }
            p.setPassengerType(PassengerType.ADULT);
            pList.add(p);
        }
        requestDto.setPassengers(pList);

        return renderForm(requestDto, model, true);
    }

    private String renderForm(ReservationRequestDto request, Model model, boolean initial) {
        Ticket outbound = ticketCatalogService.getTicketById(request.getTicketId());
        List<Ticket> fares = new ArrayList<>();
        fares.add(outbound);
        if (request.getReturnTicketId() != null) {
            Ticket inbound = ticketCatalogService.getTicketById(request.getReturnTicketId());
            if (!TripInventory.isReturn(outbound, inbound, request.getReturnDate())) {
                throw new BusinessException("Chuyến về không phù hợp với chiều đi hoặc ngày về.");
            }
            fares.add(inbound);
        }
        List<List<Ticket>> legs = new ArrayList<>();
        Map<Long, Map<PassengerType, BigDecimal>> prices = new LinkedHashMap<>();
        int partySize = request.getPassengers().size();
        boolean enoughSeats = partySize >= 1 && partySize <= 5;
        for (Ticket fare : fares) {
            List<Ticket> seats = TripInventory.seats(fare,
                    ticketCatalogService.getTicketsByVehicle(fare.getVehicleCode(), fare.getDepartureTime()));
            List<Ticket> available = TripInventory.available(seats);
            boolean returning = !legs.isEmpty();
            legs.add(seats);
            enoughSeats = enoughSeats && !fareAvailability.availableFares(available, partySize).isEmpty();
            var strategy = strategies.getStrategy(fare.getTransportType());
            for (Ticket seat : available) {
                Map<PassengerType, BigDecimal> amounts = new java.util.EnumMap<>(PassengerType.class);
                for (PassengerType type : PassengerType.values()) {
                    amounts.put(type, strategy.calculatePrice(seat, type, seat.getExtraFee()));
                }
                prices.put(seat.getId(), amounts);
            }
            if (initial) {
                for (int i = 0; i < Math.min(request.getPassengers().size(), available.size()); i++) {
                    String number = available.get(i).getSeatNumber();
                    PassengerDto passenger = request.getPassengers().get(i);
                    if (returning) passenger.setReturnSeatNumber(number);
                    else passenger.setSeatNumber(number);
                }
            }
        }
        model.addAttribute("ticket", outbound);
        model.addAttribute("fares", fares);
        model.addAttribute("legs", legs);
        model.addAttribute("seatPrices", prices);
        model.addAttribute("enoughSeats", enoughSeats);
        model.addAttribute("bookingRequest", request);
        model.addAttribute("passengerTypes", outbound.getTransportType() == TransportType.AIR
                ? List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.INFANT)
                : List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.STUDENT, PassengerType.SENIOR));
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

        // Đảm bảo tất cả các vé đã xuất (ISSUED) đều có Base64 QR Code hợp lệ
        if (reservation.getTickets() != null) {
            for (Ticket t : reservation.getTickets()) {
                if (t.getStatus() == com.dulich.ticketmanagement.entity.enums.TicketStatus.ISSUED &&
                        (t.getQrCodeData() == null || !t.getQrCodeData().startsWith("data:image"))) {
                    String payload = (t.getQrCodeData() != null && !t.getQrCodeData().isEmpty())
                            ? t.getQrCodeData()
                            : ("ETICKET:" + t.getTicketCode() + "|RES:" + reservation.getBookingCode() + "|PAX:" + t.getPassengerName() + "|SEAT:" + t.getSeatNumber());
                    t.setQrCodeData(qrCodeService.generateBase64QrCode(payload, 200, 200));
                }
            }
        }

        model.addAttribute("reservation", reservation);
        LocalDateTime paymentDeadline = reservation.getPaymentDeadline();
        model.addAttribute("expiresAtMillis", paymentDeadline == null ? 0L :
                paymentDeadline.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
        LocalDateTime now = LocalDateTime.now();
        model.addAttribute("now", now);
        Authentication viewer = SecurityContextHolder.getContext().getAuthentication();
        boolean exchangeAllowed = viewer != null && viewer.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TRAVELER") || authority.getAuthority().equals("ROLE_AGENT"))
                && reservation.getStatus() == ReservationStatus.CONFIRMED
                && reservation.getTransDetails().stream().noneMatch(transaction ->
                        transaction.getPaymentStatus() == PaymentStatus.SUCCESS && transaction.getPaymentCode().matches("VNP[0-9]+"));
        model.addAttribute("canExchangeOut", exchangeAllowed && reservation.getTickets().stream()
                .anyMatch(ticket -> !reservation.isReturnTicket(ticket) && ticket.getEffectiveDepartureTime().isAfter(now)));
        model.addAttribute("canExchangeReturn", exchangeAllowed && reservation.getTickets().stream()
                .anyMatch(ticket -> reservation.isReturnTicket(ticket) && ticket.getEffectiveDepartureTime().isAfter(now)));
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
            Reservation reservation = reservationRepository.findByBookingCode(code)
                    .orElseThrow(() -> new com.dulich.ticketmanagement.exception.ResourceNotFoundException("Không tìm thấy đơn."));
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
