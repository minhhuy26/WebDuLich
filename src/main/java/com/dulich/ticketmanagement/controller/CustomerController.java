package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.service.CustomerBookingService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/my-bookings")
public class CustomerController {

    private final CustomerBookingService bookings;
    private final BookingAccess bookingAccess;

    public CustomerController(CustomerBookingService bookings, BookingAccess bookingAccess) {
        this.bookings = bookings;
        this.bookingAccess = bookingAccess;
    }

    @GetMapping
    public String showMyBookings(Model model) {
        User currentUser = bookingAccess.currentUser();
        var summary = bookings.summarize(currentUser);

        model.addAttribute("currentUser", currentUser);
        model.addAttribute("reservations", summary.reservations());
        model.addAttribute("appointments", summary.appointments());
        model.addAttribute("confirmedCount", summary.confirmedCount());
        model.addAttribute("holdingCount", summary.holdingCount());
        model.addAttribute("totalSpent", summary.totalSpent());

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
        var reservation = bookings.findForLookup(code)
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
