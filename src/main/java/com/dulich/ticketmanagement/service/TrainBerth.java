package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TransportType;

import java.util.regex.Pattern;

public record TrainBerth(int compartment, int tier, boolean left) {
    private static final Pattern POSITION = Pattern.compile(
            "^toa\\s+.+?\\s*[-–—]\\s*giường\\s+(\\d{1,9})$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    static TrainBerth from(TripSeat seat) {
        if (seat.getTransportType() != TransportType.TRAIN) return null;
        int tiers = switch (seat.getSeatClass()) {
            case "SLEEPER_6" -> 3;
            case "SLEEPER_4" -> 2;
            default -> 0;
        };
        if (tiers == 0) return null;
        var match = POSITION.matcher(seat.getSeatNumber().trim());
        if (!match.matches()) return null;
        int index = Integer.parseInt(match.group(1)) - 1;
        if (index < 0) return null;
        // Each compartment numbers beds in left/right pairs starting at the bottom tier.
        return new TrainBerth(index / (tiers * 2) + 1, (index / 2) % tiers + 1, index % 2 == 0);
    }
}
