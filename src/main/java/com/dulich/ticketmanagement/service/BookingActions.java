package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;

import java.time.LocalDateTime;
import java.util.List;

public record BookingActions(ReservationStatus status, boolean print, boolean cancel,
                             boolean exchangeOutbound, boolean exchangeReturn) {
    public static final String HOLD_EXPIRED_REASON = "Hết hạn giữ chỗ";

    public static BookingActions forOrder(Reservation order, boolean customer, LocalDateTime now) {
        ReservationStatus status = displayStatus(order, now);
        List<Ticket> tickets = order.getTickets();
        boolean confirmed = status == ReservationStatus.CONFIRMED;
        boolean canPrint = confirmed && tickets.stream().anyMatch(t -> t.getStatus() == TicketStatus.ISSUED);
        boolean canCancel = cancellationBlock(order, status, now) == null;
        boolean canExchange = customer && exchangePaymentAllowed(order);
        return new BookingActions(status, canPrint, canCancel,
                canExchange && !exchangeableTickets(tickets, false, now).isEmpty(),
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

    private static String cancellationBlock(Reservation order, ReservationStatus status, LocalDateTime now) {
        return switch (status) {
            case CREATED -> null;
            case CONFIRMED -> isFuture(order.getEffectiveDepartureDate(), now)
                    ? null : "Chuyến đi đã khởi hành, không thể hủy toàn bộ đơn vé.";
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
        return leg.stream().allMatch(t -> t.getStatus() == TicketStatus.ISSUED && isFuture(t.getEffectiveDepartureTime(), now))
                ? leg : List.of();
    }

    private static boolean isFuture(LocalDateTime date, LocalDateTime now) {
        return date != null && date.isAfter(now);
    }
}
