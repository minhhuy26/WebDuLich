package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.UserRole;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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
        boolean customer = user != null && (user.getRole() == UserRole.ROLE_TRAVELER || user.getRole() == UserRole.ROLE_AGENT);
        LocalDateTime now = LocalDateTime.now();
        List<OrderCard> cards = orders.stream().map(order -> card(order, customer, now)).toList();
        long confirmedCount = cards.stream().filter(card -> card.actions().status() == ReservationStatus.CONFIRMED).count();
        long holdingCount = cards.stream().filter(card -> card.actions().status() == ReservationStatus.CREATED).count();
        return new Summary(cards, appointments, confirmedCount, holdingCount);
    }

    private OrderCard card(Reservation order, boolean customer, LocalDateTime now) {
        List<Ticket> tickets = order.getTickets();
        Ticket outbound = tickets.stream().filter(ticket -> !ticket.getReturning()).findFirst().orElse(null);
        Ticket inbound = tickets.stream().filter(Ticket::getReturning).findFirst().orElse(null);
        Journey departure = Journey.of(outbound, order.getDeparturePlace(), order.getArrivalPlace(), order.getDepartureDate());
        boolean displayOriginalReturn = Boolean.TRUE.equals(order.getIsRoundTrip())
                && (tickets.isEmpty() || order.getStatus() == ReservationStatus.CANCELLED);
        Journey returning = displayOriginalReturn || inbound != null
                ? Journey.of(inbound, order.getArrivalPlace(), order.getDeparturePlace(), order.getReturnDate()) : null;
        return new OrderCard(order, BookingActions.forOrder(order, customer, now), departure, returning,
                order.getPaymentDeadline(), order.hasScheduleConflict());
    }

    public Optional<Reservation> findForLookup(String code) {
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > 30) return Optional.empty();
        return reservations.findByBookingCode(normalized);
    }

    public OrderCard lookupSummary(Reservation order) {
        return card(order, false, LocalDateTime.now());
    }

    public record Summary(List<OrderCard> reservations, List<Reservation> appointments, long confirmedCount, long holdingCount) {}

    public record OrderCard(Reservation order, BookingActions actions, Journey outbound, Journey inbound,
                            LocalDateTime holdDeadline, boolean scheduleConflict) {}

    public record Journey(String from, String to, LocalDateTime departure, LocalDateTime arrival,
                          String vehicleCode, String carrier, boolean timeChanged) {
        private static Journey of(Ticket ticket, String from, String to, LocalDateTime departure) {
            if (ticket == null) return new Journey(from, to, departure, null, null, null, false);
            return new Journey(ticket.getDeparturePlace(), ticket.getArrivalPlace(), ticket.getEffectiveDepartureTime(),
                    ticket.getEffectiveArrivalTime(), ticket.getDisplayVehicleCode(), ticket.getDisplayVehicleName(),
                    ticket.getRevisedDepartureTime() != null);
        }
    }
}
