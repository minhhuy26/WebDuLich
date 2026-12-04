package com.dulich.ticketmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record HeldTripChangeRequest(@Positive long ticketId, @Positive Long replacementTripId,
                                    @Size(max = 50) String replacementFare,
                                    @NotBlank @Size(max = 1000) String reviewVersion) {
    @AssertTrue
    public boolean isSelectionValid() {
        return replacementTripId == null ? replacementFare != null && !replacementFare.isBlank() : replacementFare == null;
    }
}
