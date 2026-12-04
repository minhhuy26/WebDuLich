package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Ticket;

import java.math.BigDecimal;
import java.util.List;

public record TicketLeg(boolean returning, List<TravelerFare> tickets, BigDecimal subtotal) {
    static List<TicketLeg> group(Boolean roundTrip, List<Ticket> tickets) {
        TicketLeg outbound = from(false, tickets);
        TicketLeg inbound = from(true, tickets);
        return Boolean.TRUE.equals(roundTrip) || !inbound.tickets().isEmpty()
                ? List.of(outbound, inbound) : List.of(outbound);
    }

    private static TicketLeg from(boolean returning, List<Ticket> tickets) {
        List<Ticket> selected = tickets.stream().filter(ticket -> ticket.getReturning() == returning).toList();
        BigDecimal subtotal = selected.stream().map(Ticket::getFinalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TicketLeg(returning, selected.stream()
                .map(ticket -> travelerFare(ticket, selected)).toList(), subtotal);
    }

    private static TravelerFare travelerFare(Ticket ticket, List<Ticket> legTickets) {
        Ticket sharedWith = ticket.getAccompanyingTicket();
        Integer companionSequence = ticket.getPassenger().getAccompanyingPassengerSequence();
        Ticket companion = sharedWith;
        if (companion == null && companionSequence != null) {
            companion = legTickets.stream()
                    .filter(other -> other.getPassenger().getSequence() == companionSequence)
                    .findFirst().orElse(null);
        }
        return new TravelerFare(ticket, FareBenefits.label(ticket.getSeat()), companion);
    }

    public Ticket trip() {
        return tickets.isEmpty() ? null : tickets.get(0).ticket();
    }

    public record TravelerFare(Ticket ticket, String fareLabel, Ticket companion) {
        public String companionName() {
            return companion == null ? null : companion.getPassengerName();
        }

        public String sharedSeatNumber() {
            return ticket.isSharingSeat() ? companion.getSeatNumber() : null;
        }

        public String seatLabel() {
            String sharedSeat = sharedSeatNumber();
            return sharedSeat == null ? ticket.getCustomerSeatLabel() : "Ngồi chung chỗ " + sharedSeat;
        }
    }
}
