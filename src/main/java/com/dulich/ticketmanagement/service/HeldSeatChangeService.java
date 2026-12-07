package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.HeldSeatChangeRequest;
import com.dulich.ticketmanagement.dto.HeldTripChangeRequest;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.BookingPageService.SeatOption;
import com.dulich.ticketmanagement.service.strategy.TicketStrategy;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.dulich.ticketmanagement.service.SeatProximity.adjacent;

@Service
@Transactional(rollbackFor = Exception.class)
public class HeldSeatChangeService {
    private final ReservationRepository reservations;
    private final TripSeatRepository seats;
    private final TicketStrategyFactory strategies;
    private final EntityManager entityManager;
    private final AdjacentTripPlanner planner;

    public HeldSeatChangeService(ReservationRepository reservations, TripSeatRepository seats,
                                 TicketStrategyFactory strategies, EntityManager entityManager, AdjacentTripPlanner planner) {
        this.reservations = reservations;
        this.seats = seats;
        this.strategies = strategies;
        this.entityManager = entityManager;
        this.planner = planner;
    }

    @Transactional(readOnly = true)
    public Options options(Reservation reservation, long ticketId) {
        var passenger = passenger(reservation, ticketId);
        Ticket ticket = passenger.ticket();
        var inventory = TripInventory.canonicalSeats(seats.findCabins(List.of(ticket.getSeat().getTrip().getId())));
        var positions = SeatProximity.layout(inventory);
        Ticket companion = passenger.companion();
        var companionPosition = positions.get(companion.getSeatNumber());
        var strategy = strategies.getStrategy(ticket.getTransportType());
        Map<Long, ChangeQuote> quotes = new LinkedHashMap<>();
        List<SeatOption> options = inventory.stream().map(seat -> {
            var position = positions.get(seat.getSeatNumber());
            SeatOption option = SeatOption.from(seat, strategy, position, sameFare(ticket, seat));
            if (option.free() && option.inFare()) {
                BigDecimal price = fare(ticket, seat, strategy).total();
                quotes.put(option.id(), new ChangeQuote(price, groupTotal(reservation, ticket, price),
                        position != null && position.nextTo(companionPosition)));
            }
            return option;
        }).toList();
        boolean canMovePair = pairAllowed(ticket, companion) && !adjacent(positions, ticket.getSeat(), companion.getSeat())
                && quotes.values().stream().noneMatch(ChangeQuote::nearby);
        List<PairQuote> pairs = !canMovePair ? List.of()
                : pairQuotes(reservation, ticket, companion, inventory, positions, strategy);
        boolean noNearbyPair = canMovePair && pairs.isEmpty();
        List<TripChangeQuote> alternatives = noNearbyPair ? tripAlternatives(reservation, ticket) : List.of();
        List<TripChangeQuote> fares = noNearbyPair && alternatives.isEmpty() ? fareAlternatives(reservation, ticket, inventory) : List.of();
        return new Options(ticket, companion, options, Map.copyOf(quotes), pairs, noNearbyPair, alternatives, fares);
    }

    public void change(String bookingCode, HeldSeatChangeRequest request) {
        Reservation reservation = reservations.lockByBookingCode(bookingCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé."));
        entityManager.refresh(reservation);
        var passenger = passenger(reservation, request.ticketId());
        Ticket ticket = passenger.ticket();
        entityManager.refresh(ticket);
        TripSeat previous = ticket.getSeat();
        if (previous.getId() != request.previousSeatId()) {
            throw new BusinessException("Chỗ trên đơn vừa thay đổi. Vui lòng xem lại sơ đồ trước khi xác nhận.");
        }
        Long tripId = previous.getTrip().getId();
        List<TripSeat> inventory = TripInventory.canonicalSeats(seats.lockTripSeats(previous).stream()
                .filter(seat -> tripId.equals(seat.getTrip().getId())).toList());
        var strategy = strategies.getStrategy(ticket.getTransportType());
        requireActiveHold(reservation);
        strategy.validateDeparture(previous, LocalDateTime.now());
        TripSeat replacement = availableSeat(inventory, ticket, request.replacementId());
        if (request.companionReplacementId() != null || request.previousCompanionSeatId() != null) {
            changePair(reservation, ticket, passenger.companion(), replacement, inventory, strategy, request);
            return;
        }
        BookingFare fare = fare(ticket, replacement, strategy);
        if (fare.total().compareTo(request.quotedFare()) != 0) {
            throw new BusinessException("Giá chỗ vừa thay đổi. Vui lòng kiểm tra giá mới trước khi xác nhận.");
        }

        reservation.setTotalAmount(groupTotal(reservation, ticket, fare.total()));
        previous.getTickets().remove(ticket);
        ticket.setSeat(replacement);
        replacement.getTickets().add(ticket);
        ticket.setSelectedSeatNumber(replacement.getSeatNumber());
        applyFare(ticket, fare);
    }

    public void changeTrip(String bookingCode, HeldTripChangeRequest request) {
        Reservation reservation = reservations.lockByBookingCode(bookingCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé."));
        entityManager.refresh(reservation);
        var passenger = passenger(reservation, request.ticketId());
        Ticket child = passenger.ticket();
        var leg = selectedLeg(reservation, child);
        TripSeat current = child.getSeat();
        if (request.replacementFare() != null) {
            changeFare(reservation, passenger, leg, request);
            return;
        }
        TripSeat replacement = seats.findFirstByTrip_IdAndSeatClassOrderByIdAsc(request.replacementTripId(), current.getSeatClass())
                .filter(seat -> !current.getTrip().getId().equals(seat.getTrip().getId()) && TripInventory.sameRoute(current, seat))
                .orElseThrow(() -> new BusinessException("Vui lòng chọn chuyến khác cùng tuyến và hạng vé."));

        // Use the same lock order even when two groups move between the same trips in opposite directions.
        Map<Long, List<TripSeat>> cabins = new LinkedHashMap<>();
        for (TripSeat fare : List.of(current, replacement).stream().sorted(Comparator.comparing(seat -> seat.getTrip().getId())).toList()) {
            Long id = fare.getTrip().getId();
            cabins.put(id, TripInventory.canonicalSeats(seats.lockTripSeats(fare).stream()
                    .filter(seat -> id.equals(seat.getTrip().getId())).toList()));
            entityManager.refresh(fare.getTrip());
        }
        requireActiveHold(reservation);
        if (canStayOnTrip(child, passenger.companion(), cabins.get(current.getTrip().getId()))) {
            throw new BusinessException("Chuyến hiện tại đã có chỗ liền nhau. Vui lòng xem lại sơ đồ.");
        }
        var plan = planner.plan(current, otherLeg(reservation, child), child.getReturning(), members(leg),
                child.getPassenger().getSequence(), cabins.get(replacement.getTrip().getId()));
        if (plan == null) throw new BusinessException("Chuyến thay thế vừa thay đổi hoặc không còn đủ cặp chỗ. Vui lòng chọn lại.");
        var quote = tripQuote(reservation, leg, plan);
        applyLegChange(reservation, leg, quote, request);
        if (child.getReturning()) reservation.setReturnDate(plan.trip().getEffectiveDepartureTime());
        else reservation.setDepartureDate(plan.trip().getEffectiveDepartureTime());
    }

    private void changeFare(Reservation reservation, TicketLeg.TravelerFare passenger, TicketLeg leg, HeldTripChangeRequest request) {
        Ticket child = passenger.ticket();
        TripSeat current = child.getSeat();
        if (!tripAlternatives(reservation, child).isEmpty()) {
            throw new BusinessException("Đã có chuyến cùng hạng còn chỗ liền nhau. Vui lòng xem lại phương án mới.");
        }
        Long tripId = current.getTrip().getId();
        var inventory = TripInventory.canonicalSeats(seats.lockTripSeats(current).stream()
                .filter(seat -> tripId.equals(seat.getTrip().getId())).toList());
        entityManager.refresh(current.getTrip());
        requireActiveHold(reservation);
        if (canStayOnTrip(child, passenger.companion(), inventory)) {
            throw new BusinessException("Đã có chỗ liền nhau cùng hạng. Vui lòng xem lại phương án mới.");
        }
        var quote = fareAlternatives(reservation, child, inventory).stream()
                .filter(option -> option.plan().trip().getSeatClass().equals(request.replacementFare())).findFirst()
                .orElseThrow(() -> new BusinessException("Hạng vé này vừa thay đổi hoặc không còn đủ chỗ cho nhóm. Vui lòng chọn lại."));
        applyLegChange(reservation, leg, quote, request);
    }

    private void applyLegChange(Reservation reservation, TicketLeg leg, TripChangeQuote quote, HeldTripChangeRequest request) {
        if (!quote.version().equals(request.reviewVersion())) {
            throw new BusinessException("Chỗ hoặc giá vé vừa thay đổi. Vui lòng xem lại trước khi xác nhận.");
        }

        Map<Integer, Ticket> oldTickets = leg.tickets().stream().map(TicketLeg.TravelerFare::ticket)
                .collect(Collectors.toMap(ticket -> ticket.getPassenger().getSequence(), ticket -> ticket));
        oldTickets.values().forEach(ticket -> ticket.setStatus(TicketStatus.REPLACED));
        entityManager.flush();
        Map<Integer, Ticket> replacements = new LinkedHashMap<>();
        for (var line : quote.plan().assignments().stream().sorted(Comparator.comparing(line -> line.member().shared())).toList()) {
            var member = line.member();
            var sharedWith = member.shared() ? replacements.get(member.companion()) : null;
            replacements.put(member.key(), replace(reservation, oldTickets.get(member.key()), line.seat(), line.fare(), sharedWith));
        }
        reservation.setTotalAmount(quote.groupTotal());
    }

    private static boolean canStayOnTrip(Ticket child, Ticket companion, List<TripSeat> inventory) {
        var positions = SeatProximity.layout(inventory);
        var open = TripInventory.available(inventory).stream().filter(seat -> sameFare(child, seat)).toList();
        if (adjacent(positions, child.getSeat(), companion.getSeat())
                || open.stream().anyMatch(seat -> adjacent(positions, seat, companion.getSeat()))) return true;
        return pairAllowed(child, companion) && open.stream().anyMatch(first -> open.stream()
                .anyMatch(second -> adjacent(positions, first, second)));
    }

    private List<TripChangeQuote> tripAlternatives(Reservation reservation, Ticket child) {
        var leg = selectedLeg(reservation, child);
        return planner.alternatives(child.getSeat(), otherLeg(reservation, child), child.getReturning(), members(leg),
                        child.getPassenger().getSequence()).stream().map(plan -> tripQuote(reservation, leg, plan)).toList();
    }

    private List<TripChangeQuote> fareAlternatives(Reservation reservation, Ticket child, List<TripSeat> inventory) {
        var leg = selectedLeg(reservation, child);
        return planner.otherFares(child.getSeat(), members(leg), child.getPassenger().getSequence(), inventory, true)
                .stream().map(plan -> tripQuote(reservation, leg, plan)).toList();
    }

    private static TicketLeg selectedLeg(Reservation reservation, Ticket child) {
        return TicketLeg.group(reservation.getIsRoundTrip(), reservation.getTickets()).stream()
                .filter(leg -> leg.returning() == child.getReturning()).findFirst().orElseThrow();
    }

    private static TripSeat otherLeg(Reservation reservation, Ticket child) {
        return reservation.getTickets().stream().filter(ticket -> child.getReturning() != ticket.getReturning())
                .findFirst().map(Ticket::getSeat).orElse(null);
    }

    private static List<AdjacentTripPlanner.Member> members(TicketLeg leg) {
        return leg.tickets().stream().map(row -> {
            Ticket ticket = row.ticket();
            Integer companion = row.companion() == null ? null : row.companion().getPassenger().getSequence();
            return new AdjacentTripPlanner.Member(ticket.getPassenger().getSequence(), ticket.getPassengerType(),
                    ticket.getBirthDate(), companion, ticket.isSharingSeat(), ticket.getBaggageKg());
        }).toList();
    }

    private static TripChangeQuote tripQuote(Reservation reservation, TicketLeg leg, AdjacentTripPlanner.Plan plan) {
        plan = plan.withDiscount(reservation.getDiscountRate());
        BigDecimal total = reservation.getTotalAmount().subtract(leg.subtotal()).add(plan.total());
        String current = leg.tickets().stream().map(row -> row.ticket().getId() + ":" + row.ticket().getSeat().getId())
                .sorted().collect(Collectors.joining(","));
        String next = plan.assignments().stream().map(line -> line.member().key() + ":" + line.seat().getId() + ":" + amountKey(line.fare().total()))
                .sorted().collect(Collectors.joining(","));
        String version = String.join("|", current, next, plan.trip().getEffectiveDepartureTime().toString(),
                plan.trip().getEffectiveArrivalTime().toString(), amountKey(total));
        return new TripChangeQuote(plan, total, plan.total().subtract(leg.subtotal()), version);
    }

    private static String amountKey(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private void changePair(Reservation reservation, Ticket child, Ticket companion, TripSeat childSeat,
                            List<TripSeat> inventory, TicketStrategy strategy, HeldSeatChangeRequest request) {
        entityManager.refresh(companion);
        if (!pairAllowed(child, companion) || request.companionReplacementId() == null
                || !companion.getSeat().getId().equals(request.previousCompanionSeatId())) {
            throw new BusinessException("Chỗ của người đi kèm vừa thay đổi. Vui lòng xem lại sơ đồ.");
        }
        TripSeat companionSeat = availableSeat(inventory, companion, request.companionReplacementId());
        var positions = SeatProximity.layout(inventory);
        if (!adjacent(positions, childSeat, companionSeat)) {
            throw new BusinessException("Vui lòng chọn hai chỗ liền nhau trên chiều này.");
        }
        if (adjacent(positions, child.getSeat(), companion.getSeat())
                || inventory.stream().anyMatch(seat -> sameFare(child, seat) && seat.getStatus() == TicketStatus.AVAILABLE
                && adjacent(positions, seat, companion.getSeat()))) {
            throw new BusinessException("Chỗ cạnh người đi kèm đã khả dụng. Vui lòng xem lại sơ đồ.");
        }
        var shared = sharingWith(reservation, companion);
        var price = pairPrice(child, companion, shared, childSeat, companionSeat, strategy);
        if (price.total().compareTo(request.quotedFare()) != 0) {
            throw new BusinessException("Giá cặp chỗ vừa thay đổi. Vui lòng kiểm tra giá mới trước khi xác nhận.");
        }

        BigDecimal total = pairGroupTotal(reservation, child, companion, shared, price);
        // Retain the old records so their shared-seat foreign keys stay valid while the replacement pair is inserted.
        child.setStatus(TicketStatus.REPLACED);
        companion.setStatus(TicketStatus.REPLACED);
        shared.forEach(infant -> infant.setStatus(TicketStatus.REPLACED));
        entityManager.flush();

        Ticket newCompanion = replace(reservation, companion, companionSeat, price.companion(), null);
        replace(reservation, child, childSeat, price.child(), null);
        for (Ticket infant : shared) {
            replace(reservation, infant, companionSeat, price.shared(), newCompanion);
        }
        reservation.setTotalAmount(total);
    }

    private Ticket replace(Reservation reservation, Ticket old, TripSeat seat, BookingFare fare, Ticket sharingWith) {
        Ticket ticket = new Ticket();
        ticket.setPassenger(old.getPassenger());
        ticket.setReturning(old.getReturning());
        ticket.setSeat(seat);
        ticket.setAccompanyingTicket(sharingWith);
        ticket.setPreviousTicket(old);
        ticket.setBaggageKg(old.getBaggageKg());
        ticket.setSelectedSeatNumber(sharingWith == null ? seat.getSeatNumber() : null);
        applyFare(ticket, fare);
        reservation.addTicket(ticket);
        seat.getTickets().add(ticket);
        entityManager.persist(ticket);
        return ticket;
    }

    private static List<PairQuote> pairQuotes(Reservation reservation, Ticket child, Ticket companion,
                                              List<TripSeat> inventory, Map<String, SeatProximity.Position> positions,
                                              TicketStrategy strategy) {
        List<TripSeat> available = TripInventory.available(inventory);
        var shared = sharingWith(reservation, companion);
        List<PairQuote> pairs = new ArrayList<>();
        for (int first = 0; first < available.size(); first++) {
            TripSeat childSeat = available.get(first);
            if (!sameFare(child, childSeat)) continue;
            for (int second = first + 1; second < available.size(); second++) {
                TripSeat companionSeat = available.get(second);
                if (!sameFare(companion, companionSeat) || !adjacent(positions, childSeat, companionSeat)) continue;
                var normal = pairPrice(child, companion, shared, childSeat, companionSeat, strategy);
                var reversed = pairPrice(child, companion, shared, companionSeat, childSeat, strategy);
                pairs.add(normal.total().compareTo(reversed.total()) <= 0
                        ? pairQuote(reservation, child, companion, shared, childSeat, companionSeat, normal)
                        : pairQuote(reservation, child, companion, shared, companionSeat, childSeat, reversed));
            }
        }
        return pairs.stream().sorted(Comparator.comparing(PairQuote::groupTotal)).limit(5).toList();
    }

    private static PairQuote pairQuote(Reservation reservation, Ticket child, Ticket companion, List<Ticket> shared,
                                       TripSeat childSeat, TripSeat companionSeat, PairPrice price) {
        return new PairQuote(childSeat.getId(), childSeat.getSeatNumber(), companionSeat.getId(), companionSeat.getSeatNumber(),
                price.total(), pairGroupTotal(reservation, child, companion, shared, price));
    }

    private static PairPrice pairPrice(Ticket child, Ticket companion, List<Ticket> shared, TripSeat childSeat,
                                       TripSeat companionSeat, TicketStrategy strategy) {
        return new PairPrice(fare(child, childSeat, strategy), fare(companion, companionSeat, strategy),
                BookingFare.sharedSeat(companionSeat, strategy).withDiscount(companion.getReservation().getDiscountRate()), shared.size());
    }

    private static List<Ticket> sharingWith(Reservation reservation, Ticket companion) {
        return reservation.getTickets().stream().filter(ticket -> companion.equals(ticket.getAccompanyingTicket())).toList();
    }

    private static BigDecimal pairGroupTotal(Reservation reservation, Ticket child, Ticket companion,
                                             List<Ticket> shared, PairPrice price) {
        BigDecimal previouslyShared = shared.stream().map(Ticket::getFinalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        return groupTotal(reservation, child, price.total()).subtract(companion.getFinalPrice()).subtract(previouslyShared);
    }

    private static TripSeat availableSeat(List<TripSeat> inventory, Ticket ticket, long id) {
        TripSeat seat = inventory.stream().filter(candidate -> candidate.getId() == id && sameFare(ticket, candidate))
                .findFirst().orElseThrow(() -> new BusinessException("Vui lòng chọn chỗ cùng hạng trên đúng chuyến."));
        if (seat.getStatus() != TicketStatus.AVAILABLE) {
            throw new BusinessException("Chỗ vừa được giữ hoặc đã bán. Vui lòng chọn lại trên sơ đồ.");
        }
        return seat;
    }

    private static void applyFare(Ticket ticket, BookingFare fare) {
        ticket.setBasePrice(fare.base());
        ticket.setDiscount(fare.discount());
        ticket.setServiceFee(fare.service());
        ticket.setExtraFee(fare.seat());
        ticket.setBaggageFee(fare.baggage());
        ticket.setFinalPrice(fare.total());
    }

    private static TicketLeg.TravelerFare passenger(Reservation reservation, long ticketId) {
        requireActiveHold(reservation);
        var tickets = reservation.getTickets();
        var row = TicketLeg.group(reservation.getIsRoundTrip(), tickets).stream()
                .flatMap(leg -> leg.tickets().stream())
                .filter(fare -> fare.ticket().getId() == ticketId && fare.companion() != null
                        && fare.ticket().occupiesSeat())
                .findFirst().orElseThrow(() -> new BusinessException("Không tìm thấy chỗ riêng của trẻ đi cùng trong đơn này."));
        if (tickets.stream().anyMatch(ticket -> row.ticket().equals(ticket.getAccompanyingTicket()))) {
            throw new BusinessException("Chỗ này đang có hành khách ngồi chung.");
        }
        if (!row.ticket().getEffectiveDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Chuyến đã khởi hành.");
        }
        return row;
    }

    private static void requireActiveHold(Reservation reservation) {
        if (reservation.getStatus() != ReservationStatus.CREATED || reservation.getPaymentDeadline() == null
                || !reservation.getPaymentDeadline().isAfter(LocalDateTime.now())
                || reservation.getTickets().stream().anyMatch(ticket -> ticket.getStatus() != TicketStatus.HELD)) {
            throw new BusinessException("Đơn đã hết hạn giữ chỗ hoặc không còn chờ thanh toán.");
        }
    }

    private static boolean sameFare(Ticket ticket, TripSeat seat) {
        return ticket.getSeatClass().equals(seat.getSeatClass());
    }

    private static boolean pairAllowed(Ticket child, Ticket companion) {
        return companion.occupiesSeat() && sameFare(child, companion.getSeat())
                && child.getSeat().getTrip().getId().equals(companion.getSeat().getTrip().getId());
    }

    private static BookingFare fare(Ticket ticket, TripSeat seat, TicketStrategy strategy) {
        PassengerType type = ticket.getPassengerType() == PassengerType.INFANT ? PassengerType.CHILD : ticket.getPassengerType();
        return BookingFare.quote(seat, type, false, ticket.getBaggageKg(), strategy)
                .withDiscount(ticket.getReservation().getDiscountRate());
    }

    private static BigDecimal groupTotal(Reservation reservation, Ticket ticket, BigDecimal newFare) {
        return reservation.getTotalAmount().subtract(ticket.getFinalPrice()).add(newFare);
    }

    private record PairPrice(BookingFare child, BookingFare companion, BookingFare shared, int sharedCount) {
        BigDecimal total() {
            return child.total().add(companion.total()).add(shared.total().multiply(BigDecimal.valueOf(sharedCount)));
        }
    }

    public record Options(Ticket ticket, Ticket companion, List<SeatOption> seats, Map<Long, ChangeQuote> quotes,
                          List<PairQuote> pairs, boolean noNearbyPair, List<TripChangeQuote> alternatives,
                          List<TripChangeQuote> fareAlternatives) {}

    public record ChangeQuote(BigDecimal fare, BigDecimal groupTotal, boolean nearby) {}

    public record PairQuote(Long childId, String childSeat, Long companionId, String companionSeat,
                            BigDecimal fare, BigDecimal groupTotal) {}

    public record TripChangeQuote(AdjacentTripPlanner.Plan plan, BigDecimal groupTotal, BigDecimal difference, String version) {}
}
