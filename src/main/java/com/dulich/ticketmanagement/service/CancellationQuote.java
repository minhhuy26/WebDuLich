package com.dulich.ticketmanagement.service;

import java.time.LocalDateTime;

public record CancellationQuote(String unavailableReason, LocalDateTime deadline, String reviewVersion) {
    public boolean allowed() { return unavailableReason == null; }
}
