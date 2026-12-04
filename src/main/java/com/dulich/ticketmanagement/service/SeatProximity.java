package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TransportType;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class SeatProximity {
    private static final Pattern CABIN_SEAT = Pattern.compile("^(\\d{1,9})([A-F])$", Pattern.CASE_INSENSITIVE);
    private static final Pattern COACH = Pattern.compile("^toa\\s+(.+?)\\s*[-–—]\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern COACH_SEAT = Pattern.compile("^ghế\\s+(\\d{1,9})$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private SeatProximity() {}

    static boolean adjacent(Map<String, Position> positions, TripSeat first, TripSeat second) {
        if (first.getId().equals(second.getId())) return false;
        Position position = positions.get(first.getSeatNumber());
        return position != null && position.nextTo(positions.get(second.getSeatNumber()));
    }

    static Map<String, Position> layout(List<TripSeat> seats) {
        Map<String, Position> positions = new HashMap<>();
        for (TripSeat seat : seats) {
            Position position = seat.getTransportType() == TransportType.AIR ? cabin(seat) : coach(seat);
            if (position != null) positions.put(seat.getSeatNumber(), position);
        }
        Set<String> sidesWithMiddleSeat = positions.values().stream()
                .filter(position -> position.section().startsWith("air:") && position.index() == 1)
                .map(Position::section).collect(Collectors.toSet());
        positions.replaceAll((number, position) -> position.section().startsWith("air:") && position.index() == 2
                && !sidesWithMiddleSeat.contains(position.section()) ? new Position(position.section(), 1) : position);
        return positions;
    }

    private static Position cabin(TripSeat seat) {
        var match = CABIN_SEAT.matcher(seat.getSeatNumber().trim());
        if (!match.matches()) return null;
        int column = Character.toUpperCase(match.group(2).charAt(0)) - 'A';
        return new Position("air:" + Integer.parseInt(match.group(1)) + ":" + column / 3, column % 3);
    }

    private static Position coach(TripSeat seat) {
        var coach = COACH.matcher(seat.getSeatNumber().trim());
        if (!coach.matches()) return null;
        String carriage = coach.group(1).trim().toUpperCase(Locale.ROOT);
        TrainBerth berth = TrainBerth.from(seat);
        if (berth != null) return new Position("berth:" + carriage + ":" + berth.compartment(), 0);
        var match = COACH_SEAT.matcher(coach.group(2).trim());
        if (!match.matches()) return null;
        int number = Integer.parseInt(match.group(1)) - 1;
        if (number < 0) return null;
        return new Position("train:" + carriage + ":" + number / 2, number % 2);
    }

    public record Position(String section, int index) {
        boolean nextTo(Position other) {
            return other != null && section.equals(other.section) && Math.abs(index - other.index) <= 1;
        }
    }
}
