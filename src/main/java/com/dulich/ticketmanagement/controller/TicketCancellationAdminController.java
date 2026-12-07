package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

@Controller
@RequestMapping("/admin/ticket-cancellations")
public class TicketCancellationAdminController {
    private final ReservationService reservations;
    private final BookingAccess bookingAccess;

    public TicketCancellationAdminController(ReservationService reservations, BookingAccess bookingAccess) {
        this.reservations = reservations;
        this.bookingAccess = bookingAccess;
    }

    @GetMapping
    public String pending(Model model) {
        model.addAttribute("requests", reservations.pendingTicketCancellations());
        return "admin/ticket_cancellations";
    }

    @PostMapping("/{code}/{key}")
    public RedirectView decide(@PathVariable String code, @PathVariable String key, @RequestParam boolean approve,
                               RedirectAttributes flash) {
        try {
            reservations.decideTicketCancellation(code, key, approve, bookingAccess.currentUser());
            flash.addFlashAttribute("successMessage", approve ? "Đã duyệt hủy các vé trong yêu cầu."
                    : "Đã từ chối yêu cầu hủy. Vé giữ nguyên trạng thái.");
        } catch (BusinessException | ResourceNotFoundException ex) {
            flash.addFlashAttribute("errorMessage", ex.getMessage());
        }
        var redirect = new RedirectView("/admin/ticket-cancellations", true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        return redirect;
    }
}
