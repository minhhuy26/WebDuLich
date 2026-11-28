package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import java.util.List;
import java.util.regex.Pattern;

public final class TripInventory {
    private static final Pattern AIRPORT = Pattern.compile("\\(([A-Z]{3})\\)");

    private TripInventory() {}

    private static String station(String place) {
        var code = AIRPORT.matcher(place);
        return code.find() ? code.group(1) : place.trim();
    }

    public static boolean isReturn(Ticket outbound, Ticket inbound, LocalDate date) {
        return date != null && inbound.getTransportType() == outbound.getTransportType()
                && inbound.getDepartureTime().toLocalDate().equals(date)
                && inbound.getDepartureTime().isAfter(outbound.getArrivalTime())
                && station(inbound.getDeparturePlace()).equalsIgnoreCase(station(outbound.getArrivalPlace()))
                && station(inbound.getArrivalPlace()).equalsIgnoreCase(station(outbound.getDeparturePlace()));
    }

    public static List<Ticket> seats(Ticket fare, List<Ticket> trip) {
        Fare selected = Fare.of(fare);
        return trip.stream().filter(t -> Fare.of(t).equals(selected))
                .sorted(Comparator.comparing(t -> !t.getId().equals(fare.getId())))
                .toList();
    }

    private record Fare(TransportType type, String code, LocalDateTime departure, String from, String to,
                        String seatClass, BigDecimal base, BigDecimal extra) {
        static Fare of(Ticket t) {
            return new Fare(t.getTransportType(), t.getVehicleCode(), t.getDepartureTime(), t.getDeparturePlace(),
                    t.getArrivalPlace(), t.getSeatClass(), t.getBasePrice().stripTrailingZeros(),
                    t.getExtraFee().stripTrailingZeros());
        }
    }

    public static List<Ticket> availableFares(List<Ticket> inventory, int passengers) {
        checkPartySize(passengers);
        LocalDateTime now = LocalDateTime.now();
        var groups = inventory.stream().filter(t -> t.getStatus() == TicketStatus.AVAILABLE
                        && t.getDepartureTime().isAfter(now))
                .collect(Collectors.groupingBy(Fare::of, LinkedHashMap::new, Collectors.toList()));
        return groups.values().stream()
                .filter(group -> group.size() >= passengers)
                .map(group -> group.stream().min(Comparator.comparing(Ticket::getId)).orElseThrow())
                .sorted(Comparator.comparing(Ticket::getDepartureTime)).toList();
    }

    public static List<Ticket> available(List<Ticket> seats) {
        return seats.stream().filter(t -> t.getStatus() == TicketStatus.AVAILABLE).toList();
    }

    public static void checkPartySize(int passengers) {
        if (passengers < 1 || passengers > 5) {
            throw new BusinessException("Mỗi đơn cần từ 1 đến 5 hành khách.");
        }
    }
}
