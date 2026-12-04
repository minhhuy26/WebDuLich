package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import com.dulich.ticketmanagement.service.strategy.TicketStrategy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CatalogCards {
    private final TripSeatRepository seats;
    private final TicketStrategyFactory strategies;

    public CatalogCards(TripSeatRepository seats, TicketStrategyFactory strategies) {
        this.seats = seats;
        this.strategies = strategies;
    }

    public List<Card> build(List<TripSeat> matches, int passengers) {
        if (matches.isEmpty()) return List.of();
        var tripIds = matches.stream().map(seat -> seat.getTrip().getId()).distinct().toList();
        // Keep batches below SQL Server's query parameter limit.
        var inventory = new ArrayList<TripSeat>();
        for (int start = 0; start < tripIds.size(); start += 500) {
            inventory.addAll(seats.findCabins(tripIds.subList(start, Math.min(start + 500, tripIds.size()))));
        }
        var byTrip = inventory.stream().collect(Collectors.groupingBy(s -> s.getTrip().getId()));
        LocalDateTime now = LocalDateTime.now();
        return tripIds.stream().map(id -> summarize(byTrip.getOrDefault(id, List.of()), now, passengers))
                .filter(Objects::nonNull).toList();
    }

    public TripSeat resolve(Long tripId, String seatClass) {
        if (tripId == null || seatClass == null || seatClass.isBlank()) {
            throw new BusinessException("Vui lòng chọn chuyến và hạng vé.");
        }
        List<TripSeat> inventory = seats.findCabins(List.of(tripId));
        Card card = summarize(inventory, LocalDateTime.now(), 1);
        if (card != null) {
            for (Fare fare : card.fares()) {
                if (fare.code().equalsIgnoreCase(seatClass.trim()) && fare.free() > 0) {
                    return inventory.stream().filter(seat -> seat.getId().equals(fare.representativeId())).findFirst().orElseThrow();
                }
            }
        }
        throw new BusinessException("Hạng vé đã hết chỗ hoặc chuyến không còn nhận đặt. Vui lòng chọn lại.");
    }

    private Card summarize(List<TripSeat> inventory, LocalDateTime now, int passengers) {
        if (inventory.isEmpty()) return null;
        TripSeat trip = inventory.get(0);
        var strategy = strategies.getStrategy(trip.getTransportType());
        if (!strategy.canBookAt(trip, now)) return null;
        int free = (int)inventory.stream().filter(CatalogCards::isFree).count();
        var rules = strategy.rules();
        int remaining = free;
        if (trip.getTransportType() == TransportType.AIR && rules.limitsAdvanceSales(trip.getEffectiveDepartureTime(), now)) {
            remaining = Math.min(free, Math.max(0, rules.getAdvanceSeatLimit() - (inventory.size() - free)));
        }
        if (remaining == 0) return null;
        final int limit = remaining;
        var byClass = inventory.stream().collect(Collectors.groupingBy(TripSeat::getSeatClass));
        List<Fare> fares = byClass.values().stream().map(group -> offer(group, limit, passengers, strategy))
                .sorted(Comparator.comparingInt((Fare fare) -> fare.free() == 0 ? 1 : 0).thenComparing(Fare::price)
                        .thenComparing(Fare::code)).toList();
        String featuredClass = trip.getTransportType() == TransportType.AIR ? "ECONOMY" : "HARD_SEAT";
        Fare featured = fares.stream().filter(fare -> featuredClass.equalsIgnoreCase(fare.code()))
                .findFirst().orElse(fares.get(0));
        return new Card(trip, remaining, featured, fares);
    }

    private Fare offer(List<TripSeat> group, int limit, int passengers, TicketStrategy strategy) {
        boolean automatic = strategy.assignsSeatAutomatically(group.get(0), passengers);
        var prices = group.stream().map(s -> new SeatPrice(s, BookingFare.quote(s, PassengerType.ADULT, automatic, 0, strategy).total()))
                .sorted(Comparator.comparing(SeatPrice::price).thenComparing(p -> p.seat().getId())).toList();
        var available = prices.stream().filter(price -> isFree(price.seat())).toList();
        var best = available.isEmpty() ? prices.get(0) : available.get(0);
        TripSeat seat = best.seat();
        boolean from = available.stream().anyMatch(price -> price.price().compareTo(best.price()) != 0);
        return new Fare(seat.getSeatClass(), FareBenefits.label(seat), FareBenefits.description(seat),
                Math.min(available.size(), limit), best.price(), from, seat.getId(), berthFares(prices));
    }

    private List<BerthFare> berthFares(List<SeatPrice> prices) {
        Map<Integer, List<SeatPrice>> byTier = new TreeMap<>();
        for (SeatPrice price : prices) {
            TrainBerth berth = TrainBerth.from(price.seat());
            if (berth != null) byTier.computeIfAbsent(berth.tier(), tier -> new ArrayList<>()).add(price);
        }
        return byTier.entrySet().stream().map(entry -> {
            List<SeatPrice> tier = entry.getValue();
            var available = tier.stream().filter(price -> isFree(price.seat())).toList();
            BigDecimal minimum = (available.isEmpty() ? tier.get(0) : available.get(0)).price();
            boolean from = available.stream().anyMatch(price -> price.price().compareTo(minimum) != 0);
            return new BerthFare(entry.getKey(), minimum, from, !available.isEmpty());
        }).toList();
    }

    private static boolean isFree(TripSeat seat) {
        return seat.getStatus() == TicketStatus.AVAILABLE;
    }

    private record SeatPrice(TripSeat seat, BigDecimal price) {}
    public record BerthFare(int tier, BigDecimal price, boolean from, boolean available) {}
    public record Fare(String code, String label, String description, int free, BigDecimal price, boolean from,
                       Long representativeId, List<BerthFare> berthFares) {}
    public record Card(TripSeat trip, int free, Fare featured, List<Fare> fares) {
        public BigDecimal price() { return featured.price(); }
        public String carrier() { return trip.getDisplayVehicleName(); }
        public String code() { return trip.getDisplayVehicleCode(); }
    }
}
