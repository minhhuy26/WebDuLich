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
        String normalized = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (!normalized.isEmpty() && reservation.getCustomerPhone() != null
                && normalized.equals(reservation.getCustomerPhone().replaceAll("[^0-9]", ""))) {
            session.setAttribute(key, true);
            return true;
        }
        return false;
    }
}
