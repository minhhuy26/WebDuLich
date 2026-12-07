package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.DraftTripChoiceRequest;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@Service
@Transactional(readOnly = true)
public class DraftTripChangeService {
    private final TicketCatalogService catalog;
    private final AdjacentTripPlanner planner;
    private final TripSeatRepository seats;
    private final TicketStrategyFactory strategies;

    public DraftTripChangeService(TicketCatalogService catalog, AdjacentTripPlanner planner,
                                  TripSeatRepository seats, TicketStrategyFactory strategies) {
        this.catalog = catalog;
        this.planner = planner;
        this.seats = seats;
        this.strategies = strategies;
    }

    public Choices alternatives(ReservationRequestDto booking, DraftTripChoiceRequest choice) {
        var people = booking.getPassengers();
        if (choice.tripLeg() < 0 || choice.tripLeg() > 1 || choice.tripPassenger() < 0 || choice.tripPassenger() >= people.size()
                || booking.getTicketId() == null || (choice.tripLeg() == 1 && booking.getReturnTicketId() == null)) {
            throw new BusinessException("Vui lòng chọn đúng hành khách và chiều cần đổi.");
        }
        TripSeat outbound = catalog.getTicketById(booking.getTicketId());
        TripSeat inbound = booking.getReturnTicketId() == null ? null : catalog.getTicketById(booking.getReturnTicketId());
        var type = outbound.getTransportType();
        var departure = outbound.getEffectiveDepartureTime().toLocalDate();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        if (people.stream().anyMatch(person -> !PassengerDetails.isBookableType(person.getPassengerType())
                || !PassengerDetails.matchesAge(person.getPassengerType(), person.getBirthDate(), departure, type)
                || person.getBirthDate().isAfter(today))) {
            throw new BusinessException("Nhập đúng ngày sinh và đối tượng của từng hành khách để tìm chuyến thay thế.");
        }
        PassengerParty.validate(people, type, departure);
        var party = IntStream.range(0, people.size()).mapToObj(index -> {
            var person = people.get(index);
            Integer companion = PassengerParty.requiresCompanion(person, type, departure) ? person.getAccompanyingPassengerIndex() : null;
            return new AdjacentTripPlanner.Member(index, person.getPassengerType(), person.getBirthDate(), companion,
                    PassengerParty.sharesSeat(person, type), person.getBaggageKg());
        }).toList();
        var child = party.get(choice.tripPassenger());
        if (child.shared() || child.companion() == null) throw new BusinessException("Vui lòng chọn trẻ có chỗ riêng và người đi kèm.");
        boolean returning = choice.tripLeg() == 1;
        TripSeat current = returning ? inbound : outbound;
        int discountRate = BookingDiscount.rate(inbound != null, PassengerParty.seatCount(people, type));
        var trips = planner.alternatives(current, returning ? outbound : inbound, returning, party, child.key()).stream()
                .map(plan -> plan.withDiscount(discountRate)).toList();
        if (!trips.isEmpty()) return new Choices(trips, List.of());

        var inventory = TripInventory.canonicalSeats(seats.findCabins(List.of(current.getTrip().getId())));
        var currentFare = TripInventory.bookingSeats(current, inventory, returning ? booking.getReturnTripId() != null : booking.getTripId() != null);
        Map<Integer, TripSeat> assigned = new HashMap<>();
        for (var member : party) {
            if (member.shared()) continue;
            var person = people.get(member.key());
            String number = returning ? person.getReturnSeatNumber() : person.getSeatNumber();
            currentFare.stream().filter(seat -> seat.getSeatNumber().equals(number)).findFirst()
                    .ifPresent(seat -> assigned.put(member.key(), seat));
        }
        if (canKeepCurrentFare(child, inventory, currentFare, assigned)) {
            throw new BusinessException("Hạng hiện tại đã có chỗ liền nhau. Vui lòng xem lại sơ đồ.");
        }
        BigDecimal original = currentTotal(current, party, assigned, discountRate);
        var fares = planner.otherFares(current, party, child.key(), inventory, false).stream()
                .map(plan -> plan.withDiscount(discountRate))
                .map(plan -> new FareChoice(plan, original == null ? null : plan.total().subtract(original))).toList();
        return new Choices(trips, fares);
    }

    private static boolean canKeepCurrentFare(AdjacentTripPlanner.Member child, List<TripSeat> inventory,
                                              List<TripSeat> currentFare, Map<Integer, TripSeat> assigned) {
        var positions = SeatProximity.layout(inventory);
        TripSeat childSeat = assigned.get(child.key());
        TripSeat companion = assigned.get(child.companion());
        if (childSeat != null && companion != null && SeatProximity.adjacent(positions, childSeat, companion)) return true;
        var open = TripInventory.available(currentFare).stream().filter(seat -> !assigned.containsValue(seat)).toList();
        return (companion != null && open.stream().anyMatch(seat -> SeatProximity.adjacent(positions, seat, companion)))
                || open.stream().anyMatch(first -> open.stream().anyMatch(second -> SeatProximity.adjacent(positions, first, second)));
    }

    private BigDecimal currentTotal(TripSeat current, List<AdjacentTripPlanner.Member> party,
                                    Map<Integer, TripSeat> assigned, int discountRate) {
        if (assigned.size() != party.stream().filter(member -> !member.shared()).count()
                || assigned.values().stream().map(TripSeat::getId).distinct().count() != assigned.size()) return null;
        var strategy = strategies.getStrategy(current.getTransportType());
        return party.stream().map(member -> {
            TripSeat seat = assigned.get(member.shared() ? member.companion() : member.key());
            return AdjacentTripPlanner.quotedFare(member, seat, strategy).withDiscount(discountRate).total();
        }).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void apply(ReservationRequestDto booking, boolean returning, AdjacentTripPlanner.Plan replacement) {
        TripSeat trip = replacement.trip();
        if (returning) {
            booking.setReturnTicketId(trip.getId());
            booking.setReturnTripId(trip.getTrip().getId());
            booking.setReturnSeatClass(trip.getSeatClass());
            booking.setReturnDate(trip.getEffectiveDepartureTime().toLocalDate());
        } else {
            booking.setTicketId(trip.getId());
            booking.setTripId(trip.getTrip().getId());
            booking.setSeatClass(trip.getSeatClass());
            booking.setVehicleCode(trip.getVehicleCode());
            booking.setVehicleName(trip.getVehicleName());
            booking.setDeparturePlace(trip.getDeparturePlace());
            booking.setArrivalPlace(trip.getArrivalPlace());
            booking.setDepartureDate(trip.getEffectiveDepartureTime().toLocalDate());
        }
        for (var assignment : replacement.assignments()) {
            var passenger = booking.getPassengers().get(assignment.member().key());
            String number = assignment.member().shared() ? "SHARED" : assignment.seat().getSeatNumber();
            if (returning) passenger.setReturnSeatNumber(number);
            else passenger.setSeatNumber(number);
        }
    }

    public record FareChoice(AdjacentTripPlanner.Plan plan, BigDecimal difference) {}

    public record Choices(List<AdjacentTripPlanner.Plan> trips, List<FareChoice> fares) {}
}
