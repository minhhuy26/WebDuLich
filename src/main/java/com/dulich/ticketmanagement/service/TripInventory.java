package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TravelPlace;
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

public final class TripInventory {
    private TripInventory() {
    }

    public static boolean isReturn(Ticket outbound, Ticket inbound, LocalDate date) {
        return date != null && inbound.getTransportType() == outbound.getTransportType()
                && inbound.getEffectiveDepartureTime().toLocalDate().equals(date)
                && inbound.getEffectiveDepartureTime().isAfter(outbound.getEffectiveArrivalTime())
                && TravelPlace.same(inbound.getDeparturePlace(), outbound.getArrivalPlace())
                && TravelPlace.same(inbound.getArrivalPlace(), outbound.getDeparturePlace());
    }

    public static boolean sameRoute(Ticket left, Ticket right) {
        return left.getTransportType() == right.getTransportType()
                && TravelPlace.same(left.getDeparturePlace(), right.getDeparturePlace())
                && TravelPlace.same(left.getArrivalPlace(), right.getArrivalPlace());
    }

    public static boolean sameTrip(Ticket left, Ticket right) {
        return sameRoute(left, right) && left.getVehicleCode().equals(right.getVehicleCode())
                && left.getDepartureTime().equals(right.getDepartureTime());
    }

    public static List<Ticket> canonicalSeats(List<Ticket> trip) {
        var seatNumbers = new java.util.HashSet<String>();
        return trip.stream().sorted(Comparator.comparing((Ticket t) -> t.getStatus() == TicketStatus.AVAILABLE)
                        .thenComparing(Ticket::getId))
                .filter(t -> seatNumbers.add(t.getSeatNumber().trim().toUpperCase(java.util.Locale.ROOT)))
                .toList();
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

    public static List<Ticket> upcomingTrips(List<Ticket> tickets) {
        LocalDateTime now = LocalDateTime.now();
        return tickets.stream().filter(ticket -> ticket.getEffectiveDepartureTime().isAfter(now))
                .sorted(Comparator.comparing(Ticket::getEffectiveDepartureTime))
                .collect(Collectors.toMap(Trip::of, ticket -> ticket, (first, duplicate) -> first, LinkedHashMap::new))
                .values().stream().toList();
    }

    record Trip(TransportType type, String code, LocalDateTime time, String from, String to) {
        static Trip of(Ticket ticket) {
            return new Trip(ticket.getTransportType(), ticket.getVehicleCode(), ticket.getDepartureTime(),
                    ticket.getDeparturePlace(), ticket.getArrivalPlace());
        }
    }

    public static List<Ticket> availableFares(List<Ticket> inventory, int passengers) {
        checkPartySize(passengers);
        var groups = inventory.stream().filter(t -> t.getStatus() == TicketStatus.AVAILABLE)
                .collect(Collectors.groupingBy(Fare::of, LinkedHashMap::new, Collectors.toList()));
        return groups.values().stream()
                .filter(group -> group.size() >= passengers)
                .map(group -> group.stream().min(Comparator.comparing(Ticket::getId)).orElseThrow())
                .sorted(Comparator.comparing(Ticket::getEffectiveDepartureTime)).toList();
    }

    public static boolean canBookAt(Ticket ticket, LocalDateTime now) {
        var departure = ticket.getEffectiveDepartureTime();
        return departure.isAfter(now) && (ticket.getTransportType() != TransportType.TRAIN
                || !departure.isBefore(now.plusMinutes(30)));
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
