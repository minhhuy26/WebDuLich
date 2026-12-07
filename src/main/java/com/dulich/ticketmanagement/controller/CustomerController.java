package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.dto.BookingLookupRequest;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.service.BookingPageService;
import com.dulich.ticketmanagement.service.CustomerBookingService;
import com.dulich.ticketmanagement.service.CustomerTransactionService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

@Controller
@RequestMapping("/my-bookings")
public class CustomerController {

    private final CustomerBookingService bookings;
    private final BookingAccess bookingAccess;
    private final BookingPageService bookingPages;
    private final CustomerTransactionService transactions;

    public CustomerController(CustomerBookingService bookings, BookingAccess bookingAccess, BookingPageService bookingPages,
                              CustomerTransactionService transactions) {
        this.bookings = bookings;
        this.bookingAccess = bookingAccess;
        this.bookingPages = bookingPages;
        this.transactions = transactions;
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

        return "customer/my_bookings";
    }

    @GetMapping("/transactions")
    public String showTransactions(@RequestParam(defaultValue = "false") boolean exchanges,
                                   @RequestParam(defaultValue = "0") int page, Model model) {
        User currentUser = bookingAccess.currentUser();
        model.addAttribute("exchanges", exchanges);
        model.addAttribute("history", exchanges ? transactions.exchanges(currentUser, page)
                : transactions.payments(currentUser, page));
        return "customer/transaction_history";
    }

    @GetMapping("/lookup")
    public String showLookupForm(@RequestParam(required = false) String code, Model model) {
        model.addAttribute("lookup", new BookingLookupRequest(code != null && code.length() <= 30 ? code : null, null));
        return "customer/guest_lookup";
    }

    @PostMapping("/lookup")
    public ModelAndView handleLookupPost(@Valid @ModelAttribute("lookup") BookingLookupRequest lookup,
                                         BindingResult errors, HttpSession session) {
        if (errors.hasErrors()) {
            return new ModelAndView("customer/guest_lookup", "errorMessage", "Vui lòng nhập mã đặt chỗ và số điện thoại khi đặt vé.");
        }
        var reservation = bookings.findForLookup(lookup.code())
                .filter(order -> bookingAccess.verifyLookup(order, lookup.phone(), session));
        if (reservation.isEmpty()) {
            return new ModelAndView("customer/guest_lookup", "errorMessage",
                    "Chưa xác minh được đơn vé. Kiểm tra mã đặt chỗ, số điện thoại và tài khoản dùng để đặt vé.");
        }
        var redirect = new RedirectView("/my-bookings/lookup/result/" + reservation.get().getBookingCode(), true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }

    @GetMapping("/lookup/result/{code}")
    public String showLookupResult(@PathVariable String code, HttpSession session, Model model, RedirectAttributes flash) {
        var reservation = bookings.findForLookup(code).filter(order -> bookingAccess.allowsLookupResult(order, session));
        if (reservation.isEmpty()) {
            flash.addAttribute("code", code);
            flash.addFlashAttribute("errorMessage", "Nhập mã đặt chỗ và số điện thoại để xác minh đơn vé.");
            return "redirect:/my-bookings/lookup";
        }
        var order = reservation.get();
        var summary = bookings.lookupSummary(order);
        model.addAttribute("item", summary);
        if (summary.actions().status() == ReservationStatus.CONFIRMED) {
            model.addAttribute("issuedLegs", bookingPages.issuedLegs(order));
        }
        return "customer/lookup_result";
    }
}
