package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Controller
@RequestMapping("/my-bookings")
public class CustomerController {

    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;
    private final BookingAccess bookingAccess;

    @Autowired
    public CustomerController(UserRepository userRepository,
                              ReservationRepository reservationRepository, BookingAccess bookingAccess) {
        this.userRepository = userRepository;
        this.reservationRepository = reservationRepository;
        this.bookingAccess = bookingAccess;
    }

    @GetMapping
    public String showMyBookings(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        User currentUser = userRepository.findByUsername(username).orElse(null);

        List<Reservation> reservations = new ArrayList<>();
        List<Reservation> appointments = new ArrayList<>();
        BigDecimal totalSpent = BigDecimal.ZERO;
        long confirmedCount = 0;
        long holdingCount = 0;

        if (currentUser != null) {
            reservations = reservationRepository.findByUserIdOrderByCreatedAtDesc(currentUser.getId());
            appointments = reservations.stream().filter(r -> Boolean.TRUE.equals(r.getHasConsultation())).toList();

            for (Reservation r : reservations) {
                if (r.getStatus() == ReservationStatus.CONFIRMED) {
                    confirmedCount++;
                    totalSpent = totalSpent.add(r.getTotalAmount());
                } else if (r.getStatus() == ReservationStatus.CREATED) {
                    holdingCount++;
                }
            }
        }

        model.addAttribute("currentUser", currentUser);
        model.addAttribute("reservations", reservations);
        model.addAttribute("appointments", appointments);
        model.addAttribute("confirmedCount", confirmedCount);
        model.addAttribute("holdingCount", holdingCount);
        model.addAttribute("totalSpent", totalSpent);

        return "customer/my_bookings";
    }

    @GetMapping("/lookup")
    public String showLookupForm(@RequestParam(required = false) String code, Model model) {
        model.addAttribute("code", code);
        return "customer/guest_lookup";
    }

    @PostMapping("/lookup")
    public String handleLookupPost(@RequestParam(defaultValue = "") String code,
                                   @RequestParam(defaultValue = "") String phone,
                                   jakarta.servlet.http.HttpSession session, Model model) {
        var reservation = reservationRepository.findByBookingCode(code.trim().toUpperCase(java.util.Locale.ROOT))
                .filter(r -> bookingAccess.allows(r, phone, session));
        if (reservation.isEmpty()) {
            model.addAttribute("errorMessage", "Mã đặt chỗ hoặc số điện thoại chưa đúng.");
            model.addAttribute("phone", phone);
            return showLookupForm(code, model);
        }
        String bookingCode = reservation.get().getBookingCode();
        session.setAttribute("AUTH_BOOKING_" + bookingCode, true);
        return "redirect:/reservations/" + bookingCode;
    }
}
