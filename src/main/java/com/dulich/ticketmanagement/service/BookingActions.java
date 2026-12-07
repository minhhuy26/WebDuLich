package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record BookingActions(ReservationStatus status, boolean print, boolean cancel,
                             boolean exchangeOutbound, boolean exchangeReturn) {
    public static final String HOLD_EXPIRED_REASON = "Hết hạn giữ chỗ";

    public static BookingActions forOrder(Reservation order, boolean customer, LocalDateTime now) {
        ReservationStatus status = displayStatus(order, now);
        List<Ticket> tickets = order.getTickets();
        boolean confirmed = status == ReservationStatus.CONFIRMED;
        boolean canPrint = confirmed && tickets.stream().anyMatch(t -> t.getStatus() == TicketStatus.ISSUED);
        boolean canCancel = confirmed ? !cancellationGroups(order, now).isEmpty()
                : cancellationBlock(order, status, now) == null;
        boolean canExchange = customer && exchangePaymentAllowed(order);
        return new BookingActions(status, canPrint, canCancel,
                (canExchange && !exchangeableTickets(tickets, false, now).isEmpty())
                        || (customer && !exchangeableHeldOutbound(order, now).isEmpty()),
                canExchange && !exchangeableTickets(tickets, true, now).isEmpty());
    }

    private static ReservationStatus displayStatus(Reservation order, LocalDateTime now) {
        ReservationStatus status = order.getStatus();
        if ((status == ReservationStatus.CREATED && !isFuture(order.getPaymentDeadline(), now))
                || (status == ReservationStatus.CANCELLED && HOLD_EXPIRED_REASON.equals(order.getCancelReason()))) {
            return ReservationStatus.EXPIRED;
        }
        return status;
    }

    public static String cancellationBlock(Reservation order, LocalDateTime now) {
        return cancellationBlock(order, displayStatus(order, now), now);
    }

    public static Map<Ticket, List<Ticket>> cancellationGroups(Reservation order, LocalDateTime now) {
        Map<Ticket, List<Ticket>> groups = new LinkedHashMap<>();
        ReservationStatus status = displayStatus(order, now);
        if (status != ReservationStatus.CREATED && status != ReservationStatus.CONFIRMED) return groups;

        TicketStatus cancellable = status == ReservationStatus.CREATED ? TicketStatus.HELD : TicketStatus.ISSUED;
        List<Ticket> tickets = order.getTickets();
        var rows = TicketLeg.group(order.getIsRoundTrip(), tickets).stream().flatMap(leg -> leg.tickets().stream()).toList();
        for (Ticket selected : tickets) {
            List<Ticket> group = selected.getReturning() ? List.of(selected) : tickets.stream()
                    .filter(ticket -> ticket.getPassenger().equals(selected.getPassenger())).toList();
            boolean unavailable = group.stream().anyMatch(ticket -> ticket.getStatus() != cancellable
                    || ticket.isCancellationPending() || !isFuture(ticket.getEffectiveDepartureTime(), now));
            boolean leavesDependent = rows.stream().anyMatch(row ->
                    row.companion() != null && group.contains(row.companion()) && !group.contains(row.ticket()));
            if (!unavailable && !leavesDependent) groups.put(selected, group);
        }
        return groups;
    }

    private static String cancellationBlock(Reservation order, ReservationStatus status, LocalDateTime now) {
        return switch (status) {
            case CREATED -> null;
            case CONFIRMED -> order.getTickets().stream().anyMatch(ticket ->
                    ticket.getStatus() == TicketStatus.ISSUED && isFuture(ticket.getEffectiveDepartureTime(), now))
                    ? null : "Các vé còn lại đã qua giờ khởi hành.";
            case CANCELLED -> "Đơn vé này đã được hủy.";
            case EXPIRED -> "Đơn đã hết hạn giữ chỗ.";
        };
    }

    public static boolean exchangePaymentAllowed(Reservation order) {
        return order.getStatus() == ReservationStatus.CONFIRMED
                && order.getTransDetails().stream().noneMatch(payment ->
                payment.getPaymentStatus() == PaymentStatus.SUCCESS && payment.getPaymentCode().matches("VNP[0-9]+"));
    }

    public static List<Ticket> exchangeableTickets(List<Ticket> tickets, boolean returning, LocalDateTime now) {
        List<Ticket> leg = tickets.stream().filter(t -> t.getReturning() == returning).toList();
        return leg.stream().allMatch(t -> t.getStatus() == TicketStatus.ISSUED && !t.isCancellationPending()
                        && isFuture(t.getEffectiveDepartureTime(), now))
                ? leg : List.of();
    }

    public static List<Ticket> exchangeableHeldOutbound(Reservation order, LocalDateTime now) {
        if (displayStatus(order, now) != ReservationStatus.CREATED) return List.of();
        List<Ticket> tickets = order.getTickets();
        if (tickets.stream().noneMatch(Ticket::getReturning)
                || tickets.stream().anyMatch(ticket -> ticket.getStatus() != TicketStatus.HELD)) {
            return List.of();
        }
        return tickets.stream().filter(ticket -> !ticket.getReturning()).toList();
    }

    private static boolean isFuture(LocalDateTime date, LocalDateTime now) {
        return date != null && date.isAfter(now);
    }
}
