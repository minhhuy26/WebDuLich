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
                .map(ticket -> new TravelerFare(ticket, FareBenefits.label(ticket.getSeat()))).toList(), subtotal);
    }

    public Ticket trip() {
        return tickets.isEmpty() ? null : tickets.get(0).ticket();
    }

    public record TravelerFare(Ticket ticket, String fareLabel) {}
}
