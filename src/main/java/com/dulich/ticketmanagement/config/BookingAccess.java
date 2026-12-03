package com.dulich.ticketmanagement.config;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class BookingAccess {
    private final UserRepository users;

    public BookingAccess(UserRepository users) {
        this.users = users;
    }

    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authenticated(authentication) ? users.findByUsername(authentication.getName()).orElse(null) : null;
    }

    private boolean authenticated(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    public boolean allows(Reservation reservation, String phone, HttpSession session) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authenticated(authentication) && authentication.getAuthorities().stream().anyMatch(authority ->
                authority.getAuthority().equals("ROLE_ADMIN") || authority.getAuthority().equals("ROLE_OPERATOR"))) {
            return true;
        }
        User owner = reservation.getUser();
        if (owner != null) {
            return authenticated(authentication) && owner.getUsername().equals(authentication.getName());
        }

        String key = "AUTH_BOOKING_" + reservation.getBookingCode();
        if (Boolean.TRUE.equals(session.getAttribute(key))) {
            return true;
        }
        if (matchesPhone(reservation, phone)) {
            session.setAttribute(key, true);
            return true;
        }
        return false;
    }

    public boolean verifyLookup(Reservation reservation, String phone, HttpSession session) {
        if (phone == null || !phone.matches("[0-9+().\\s-]+") || !matchesPhone(reservation, phone)) return false;
        if (reservation.getUser() != null && !allows(reservation, null, session)) return false;
        if (reservation.getUser() == null) {
            session.setAttribute("AUTH_BOOKING_" + reservation.getBookingCode(), true);
        }
        session.setAttribute("LOOKUP_BOOKING_" + reservation.getBookingCode(), true);
        return true;
    }

    public boolean allowsLookupResult(Reservation reservation, HttpSession session) {
        return Boolean.TRUE.equals(session.getAttribute("LOOKUP_BOOKING_" + reservation.getBookingCode()))
                && allows(reservation, null, session);
    }

    private boolean matchesPhone(Reservation reservation, String phone) {
        String normalized = normalizePhone(phone);
        return !normalized.isEmpty() && normalized.equals(normalizePhone(reservation.getCustomerPhone()));
    }

    private String normalizePhone(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (digits.matches("84[1-9][0-9]{8}")) return "0" + digits.substring(2);
        return digits;
    }
}
