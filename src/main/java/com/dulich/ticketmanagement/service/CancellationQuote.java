package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.FarePolicy.CancellationCharge;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CancellationQuote(String unavailableReason, LocalDateTime deadline, BigDecimal basis,
                                CancellationCharge charge, BigDecimal refund, boolean legacyReconciliation, String reviewVersion) {
    public boolean allowed() { return unavailableReason == null; }

    public BigDecimal fee() { return charge == null ? BigDecimal.ZERO : charge.fee(); }
}
