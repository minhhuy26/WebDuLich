package com.dulich.ticketmanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record HeldSeatChangeRequest(@Positive long ticketId, @Positive long previousSeatId,
                                    @Positive long replacementId, @NotNull @PositiveOrZero BigDecimal quotedFare,
                                    @Positive Long previousCompanionSeatId, @Positive Long companionReplacementId) {}
