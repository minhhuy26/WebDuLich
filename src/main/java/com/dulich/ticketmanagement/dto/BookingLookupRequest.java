package com.dulich.ticketmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookingLookupRequest(@NotBlank @Size(max = 30) String code,
                                   @NotBlank @Size(max = 35) String phone) {}
