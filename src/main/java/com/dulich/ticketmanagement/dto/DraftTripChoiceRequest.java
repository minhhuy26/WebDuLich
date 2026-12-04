package com.dulich.ticketmanagement.dto;

public record DraftTripChoiceRequest(int tripLeg, int tripPassenger, Long replacementTripId, String replacementFare) {}
