package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TravelPlace;
import com.dulich.ticketmanagement.entity.Trip;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.strategy.TicketStrategy;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AdjacentTripPlanner {
    private final TripSeatRepository seats;
    private final TicketStrategyFactory strategies;
    private final TravelDates travelDates;

    public AdjacentTripPlanner(TripSeatRepository seats, TicketStrategyFactory strategies, TravelDates travelDates) {
        this.seats = seats;
        this.strategies = strategies;
        this.travelDates = travelDates;
    }

    public List<Plan> alternatives(TripSeat current, TripSeat other, boolean returning, List<Member> party, int child) {
        LocalDateTime from = travelDates.earliestDeparture();
        if (returning && other != null && other.getEffectiveArrivalTime().isAfter(from)) from = other.getEffectiveArrivalTime();
        LocalDateTime until = !returning && other != null ? other.getEffectiveDepartureTime() : LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        var candidates = seats.findTripsWithAvailableFare(current.getTransportType(), current.getTrip().getId(),
                "%" + TravelPlace.key(current.getDeparturePlace()) + "%", "%" + TravelPlace.key(current.getArrivalPlace()) + "%",
                current.getSeatClass(), from, until);
        var tripIds = candidates.stream().filter(trip -> TravelPlace.same(current.getDeparturePlace(), trip.getDeparturePlace())
                        && TravelPlace.same(current.getArrivalPlace(), trip.getArrivalPlace()))
                .sorted(Comparator.comparingLong((Trip trip) -> Math.abs(ChronoUnit.MINUTES.between(current.getEffectiveDepartureTime(), effectiveDeparture(trip))))
                        .thenComparing(Trip::getId))
                .map(Trip::getId).toList();
        List<Plan> plans = new ArrayList<>();
        for (int start = 0; start < tripIds.size() && plans.size() < 4; start += 120) {
            var ids = tripIds.subList(start, Math.min(start + 120, tripIds.size()));
            Map<Long, List<TripSeat>> cabins = seats.findCabins(ids).stream()
                    .collect(Collectors.groupingBy(seat -> seat.getTrip().getId()));
            for (Long id : ids) {
                var plan = plan(current, other, returning, party, child, cabins.getOrDefault(id, List.of()));
                if (plan != null) plans.add(plan);
                if (plans.size() == 4) break;
            }
        }
        return List.copyOf(plans);
    }

    public Plan plan(TripSeat current, TripSeat other, boolean returning, List<Member> party, int childKey,
                     List<TripSeat> inventory) {
        List<TripSeat> layout = TripInventory.canonicalSeats(inventory);
        var strategy = strategies.getStrategy(current.getTransportType());
        var free = TripInventory.available(layout);
        var eligible = free.stream().filter(seat -> compatible(current, other, returning, seat)).toList();
        return assign(eligible, party, childKey, SeatProximity.layout(layout), layout.size() - free.size(), strategy, true);
    }

    public List<Plan> otherFares(TripSeat current, List<Member> party, int childKey, List<TripSeat> inventory, boolean held) {
        var layout = TripInventory.canonicalSeats(inventory);
        var free = TripInventory.available(layout);
        var positions = SeatProximity.layout(layout);
        var strategy = strategies.getStrategy(current.getTransportType());
        var byFare = free.stream().filter(seat -> current.getTrip().getId().equals(seat.getTrip().getId())
                        && !current.getSeatClass().equals(seat.getSeatClass()))
                .collect(Collectors.groupingBy(TripSeat::getSeatClass, LinkedHashMap::new, Collectors.toList()));
        long movingSeats = held ? party.stream().filter(member -> !member.shared()).count() : 0;
        long occupied = Math.max(0, layout.size() - free.size() - movingSeats);
        return byFare.values().stream().map(eligible -> assign(eligible, party, childKey, positions, occupied, strategy, false))
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(Plan::adjacent).reversed().thenComparing(Plan::total))
                .toList();
    }

    private static Plan assign(List<TripSeat> eligible, List<Member> party, int childKey,
                               Map<String, SeatProximity.Position> positions, long occupied,
                               TicketStrategy strategy, boolean requiresPair) {
        List<Member> seated = party.stream().filter(member -> !member.shared()).toList();
        if (eligible.size() < seated.size() || eligible.isEmpty()) return null;
        List<TripSeat> open = new ArrayList<>(eligible.stream()
                .sorted(Comparator.comparing((TripSeat seat) -> seat.getBasePrice().add(strategy.selectedSeatFee(seat)))
                        .thenComparing(TripSeat::getId)).toList());

        TripSeat trip = open.get(0);
        var now = LocalDateTime.now();
        if (!strategy.canBookAt(trip, now) || !strategy.hasCapacity(trip, now, occupied, seated.size())
                || !validAges(party, trip)) return null;

        Member child = seated.stream().filter(member -> member.key() == childKey && member.companion() != null).findFirst().orElse(null);
        if (child == null || seated.stream().noneMatch(member -> child.companion() == member.key())) return null;
        Map<Integer, TripSeat> assigned = new LinkedHashMap<>();
        placeNear(child, open, assigned, positions);
        if (requiresPair && !assigned.containsKey(child.key())) return null;
        for (Member member : seated) {
            if (member.companion() != null && !assigned.containsKey(member.key())) placeNear(member, open, assigned, positions);
        }
        for (Member member : seated) {
            if (!assigned.containsKey(member.key())) assigned.put(member.key(), open.remove(0));
        }
        if (party.stream().anyMatch(member -> member.shared() && !assigned.containsKey(member.companion()))) return null;
        List<Assignment> assignments = party.stream().map(member -> {
            TripSeat seat = assigned.get(member.shared() ? member.companion() : member.key());
            return new Assignment(member, seat, quotedFare(member, seat, strategy));
        }).toList();
        var total = assignments.stream().map(line -> line.fare().total()).reduce(BigDecimal.ZERO, BigDecimal::add);
        TripSeat childSeat = assigned.get(childKey);
        TripSeat adultSeat = assigned.get(child.companion());
        return new Plan(trip, childSeat.getSeatNumber(), adultSeat.getSeatNumber(), assignments, total,
                SeatProximity.adjacent(positions, childSeat, adultSeat));
    }

    static BookingFare quotedFare(Member member, TripSeat seat, TicketStrategy strategy) {
        PassengerType priced = member.type() == PassengerType.INFANT ? PassengerType.CHILD : member.type();
        return member.shared() ? BookingFare.sharedSeat(seat, strategy)
                : BookingFare.quote(seat, priced, false, member.baggageKg(), strategy);
    }

    private static void placeNear(Member child, List<TripSeat> open, Map<Integer, TripSeat> assigned,
                                  Map<String, SeatProximity.Position> positions) {
        TripSeat existing = assigned.get(child.companion());
        for (TripSeat adult : existing == null ? List.copyOf(open) : List.of(existing)) {
            TripSeat nearby = open.stream().filter(seat -> SeatProximity.adjacent(positions, adult, seat)).findFirst().orElse(null);
            if (nearby == null) continue;
            assigned.put(child.companion(), adult);
            assigned.put(child.key(), nearby);
            open.remove(adult);
            open.remove(nearby);
            return;
        }
    }

    private static boolean validAges(List<Member> party, TripSeat trip) {
        LocalDate date = trip.getEffectiveDepartureTime().toLocalDate();
        for (Member member : party) {
            if (member.birthDate() != null && !PassengerDetails.matchesAge(member.type(), member.birthDate(), date, trip.getTransportType())) return false;
            if (member.companion() != null && party.stream().noneMatch(adult -> adult.key() == member.companion()
                    && !adult.shared() && adult.birthDate() != null && Period.between(adult.birthDate(), date).getYears() >= 18)) return false;
        }
        return true;
    }

    private boolean compatible(TripSeat current, TripSeat other, boolean returning, TripSeat seat) {
        LocalDate replacement = seat.getEffectiveDepartureTime().toLocalDate();
        if (current.getTrip().getId().equals(seat.getTrip().getId()) || !TripInventory.sameRoute(current, seat)
                || !current.getSeatClass().equals(seat.getSeatClass()) || replacement.isBefore(travelDates.minimumDate())) return false;
        if (other == null) return !returning;
        return returning ? TripInventory.isReturn(other, seat, replacement)
                : TripInventory.isReturn(seat, other, other.getEffectiveDepartureTime().toLocalDate());
    }

    private static LocalDateTime effectiveDeparture(Trip trip) {
        return trip.getRevisedDepartureTime() == null ? trip.getDepartureTime() : trip.getRevisedDepartureTime();
    }

    public record Member(int key, PassengerType type, LocalDate birthDate, Integer companion, boolean shared, int baggageKg) {}

    public record Assignment(Member member, TripSeat seat, BookingFare fare) {}

    public record Plan(TripSeat trip, String childSeat, String companionSeat, List<Assignment> assignments,
                       BigDecimal total, boolean adjacent) {
        public Plan withDiscount(int rate) {
            if (rate == 0) return this;
            var discounted = assignments.stream()
                    .map(line -> new Assignment(line.member(), line.seat(), line.fare().withDiscount(rate)))
                    .toList();
            var amount = discounted.stream().map(line -> line.fare().total()).reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Plan(trip, childSeat, companionSeat, discounted, amount, adjacent);
        }
    }
}
