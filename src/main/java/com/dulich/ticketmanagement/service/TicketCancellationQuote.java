package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Ticket;

import java.math.BigDecimal;
import java.util.List;

public record TicketCancellationQuote(Ticket selected, List<Line> lines, boolean paid,
                                      boolean legacyReconciliation, String version) {
    public BigDecimal refund() {
        return lines.stream().map(Line::refund).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record Line(Ticket ticket, BigDecimal refund) {}
}
