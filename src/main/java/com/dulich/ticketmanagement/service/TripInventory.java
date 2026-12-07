package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TravelItem;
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

    public static boolean isReturn(TravelItem outbound, TravelItem inbound, LocalDate date) {
        return date != null && inbound.getTransportType() == outbound.getTransportType()
                && inbound.getEffectiveDepartureTime().toLocalDate().equals(date)
                && inbound.getEffectiveDepartureTime().isAfter(outbound.getEffectiveArrivalTime())
                && TravelPlace.same(inbound.getDeparturePlace(), outbound.getArrivalPlace())
                && TravelPlace.same(inbound.getArrivalPlace(), outbound.getDeparturePlace());
    }

    public static boolean sameRoute(TravelItem left, TravelItem right) {
        return left.getTransportType() == right.getTransportType()
                && TravelPlace.same(left.getDeparturePlace(), right.getDeparturePlace())
                && TravelPlace.same(left.getArrivalPlace(), right.getArrivalPlace());
    }

    public static boolean sameTrip(TravelItem left, TravelItem right) {
        return sameRoute(left, right) && left.getVehicleCode().equals(right.getVehicleCode())
                && left.getDepartureTime().equals(right.getDepartureTime());
    }

    public static <T extends TravelItem> List<T> canonicalSeats(List<T> trip) {
        var seatNumbers = new java.util.HashSet<String>();
        return trip.stream().sorted(Comparator.comparing((T t) -> t.getStatus() == TicketStatus.AVAILABLE)
                        .thenComparing(TravelItem::getId))
                .filter(t -> seatNumbers.add(t.getSeatNumber().trim().toUpperCase(java.util.Locale.ROOT)))
                .toList();
    }

    public static <T extends TravelItem> List<T> seats(TravelItem fare, List<T> trip) {
        Fare selected = Fare.of(fare);
        return trip.stream().filter(t -> Fare.of(t).equals(selected))
                .sorted(Comparator.comparing(t -> !t.getId().equals(fare.getId())))
                .toList();
    }

    public static <T extends TravelItem> List<T> bookingSeats(TravelItem fare, List<T> trip, boolean byClass) {
        if (!byClass) return seats(fare, trip);
        return trip.stream().filter(seat -> sameTrip(fare, seat) && fare.getSeatClass().equals(seat.getSeatClass()))
                .sorted(Comparator.comparing(seat -> !seat.getId().equals(fare.getId()))).toList();
    }

    public static <T extends TravelItem> List<T> lowestBaseSeats(List<T> available) {
        if (available.isEmpty()) return List.of();
        BigDecimal lowest = available.stream().map(TravelItem::getBasePrice).min(BigDecimal::compareTo).orElseThrow();
        return available.stream().filter(seat -> seat.getBasePrice().compareTo(lowest) == 0).toList();
    }

    private record Fare(TransportType type, String code, LocalDateTime departure, String from, String to,
                        String seatClass, BigDecimal base) {
        static Fare of(TravelItem t) {
            return new Fare(t.getTransportType(), t.getVehicleCode(), t.getDepartureTime(), t.getDeparturePlace(),
                    t.getArrivalPlace(), t.getSeatClass(), t.getBasePrice().stripTrailingZeros());
        }
    }

    public static <T extends TravelItem> List<T> upcomingTrips(List<T> tickets) {
        LocalDateTime now = LocalDateTime.now();
        return tickets.stream().filter(ticket -> ticket.getEffectiveDepartureTime().isAfter(now))
                .sorted(Comparator.comparing(TravelItem::getEffectiveDepartureTime))
                .collect(Collectors.toMap(Trip::of, ticket -> ticket, (first, duplicate) -> first, LinkedHashMap::new))
                .values().stream().toList();
    }

    record Trip(TransportType type, String code, LocalDateTime time, String from, String to) {
        static Trip of(TravelItem ticket) {
            return new Trip(ticket.getTransportType(), ticket.getVehicleCode(), ticket.getDepartureTime(),
                    ticket.getDeparturePlace(), ticket.getArrivalPlace());
        }
    }

    public static <T extends TravelItem> List<T> availableFares(List<T> inventory, int passengers) {
        if (passengers < 1) {
            throw new BusinessException("Cần ít nhất một chỗ riêng.");
        }
        var groups = inventory.stream().filter(t -> t.getStatus() == TicketStatus.AVAILABLE)
                .collect(Collectors.groupingBy(Fare::of, LinkedHashMap::new, Collectors.toList()));
        return groups.values().stream()
                .filter(group -> group.size() >= passengers)
                .map(group -> group.stream().min(Comparator.comparing(TravelItem::getExtraFee).thenComparing(TravelItem::getId)).orElseThrow())
                .sorted(Comparator.comparing(TravelItem::getEffectiveDepartureTime)).toList();
    }

    public static <T extends TravelItem> List<T> available(List<T> seats) {
        return seats.stream().filter(t -> t.getStatus() == TicketStatus.AVAILABLE).toList();
    }

    public static void checkPartySize(int passengers) {
        if (passengers < 1 || passengers > PassengerParty.MAX_PASSENGERS) {
            throw new BusinessException("Chọn từ 1 đến 9 hành khách. Bạn có thể thêm em bé ở bước nhập thông tin.");
        }
    }
}
