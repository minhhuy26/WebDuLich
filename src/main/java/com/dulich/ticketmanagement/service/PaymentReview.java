package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;

import java.math.BigDecimal;
import java.util.List;

/** Read-only summary of the amounts recorded when seats were held. */
public record PaymentReview(List<TicketLeg> legs, BigDecimal base, BigDecimal service, BigDecimal seat,
                            BigDecimal baggage, BigDecimal recordedDifference) {

    static PaymentReview from(Reservation reservation) {
        List<Ticket> tickets = reservation.getTickets().stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.HELD).toList();
        List<TicketLeg> legs = TicketLeg.group(reservation.getIsRoundTrip(), tickets);

        BigDecimal base = BigDecimal.ZERO;
        BigDecimal service = BigDecimal.ZERO;
        BigDecimal seat = BigDecimal.ZERO;
        BigDecimal baggage = BigDecimal.ZERO;
        for (Ticket ticket : tickets) {
            base = base.add(ticket.getBasePrice());
            service = service.add(ticket.getServiceFee());
            seat = seat.add(ticket.getExtraFee());
            baggage = baggage.add(ticket.getBaggageFee());
        }
        BigDecimal difference = tickets.isEmpty() ? BigDecimal.ZERO
                : reservation.getTotalAmount().subtract(base.add(service).add(seat).add(baggage));
        return new PaymentReview(legs, base, service, seat, baggage, difference);
    }

    public boolean hasTickets() {
        return legs.stream().anyMatch(leg -> !leg.tickets().isEmpty());
    }

}
