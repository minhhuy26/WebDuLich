package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class CustomerBookingService {
    private final ReservationRepository reservations;

    public CustomerBookingService(ReservationRepository reservations) {
        this.reservations = reservations;
    }

    public Summary summarize(User user) {
        List<Reservation> orders = user == null ? List.of() : reservations.findByUserIdOrderByCreatedAtDesc(user.getId());
        List<Reservation> appointments = orders.stream().filter(order -> Boolean.TRUE.equals(order.getHasConsultation())).toList();
        BigDecimal totalSpent = BigDecimal.ZERO;
        long confirmedCount = 0;
        long holdingCount = 0;
        for (Reservation order : orders) {
            if (order.getStatus() == ReservationStatus.CONFIRMED) {
                confirmedCount++;
                totalSpent = totalSpent.add(order.getTotalAmount());
            } else if (order.getStatus() == ReservationStatus.CREATED) {
                holdingCount++;
            }
        }
        return new Summary(orders, appointments, confirmedCount, holdingCount, totalSpent);
    }

    public Optional<Reservation> findForLookup(String code) {
        return reservations.findByBookingCode(code.trim().toUpperCase(Locale.ROOT));
    }

    public record Summary(List<Reservation> reservations, List<Reservation> appointments,
                          long confirmedCount, long holdingCount, BigDecimal totalSpent) {}
}
