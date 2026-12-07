package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.function.Function;

/** Read-only summary of the amounts recorded when seats were held. */
public record PaymentReview(List<TicketLeg> legs, BigDecimal base, BigDecimal service, BigDecimal seat,
                            BigDecimal baggage, BigDecimal discount, BigDecimal recordedDifference, List<SeatWarning> seatWarnings) {

    static PaymentReview from(Reservation reservation, Function<TripSeat, Map<String, SeatProximity.Position>> layout) {
        List<Ticket> tickets = reservation.getTickets().stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.HELD).toList();
        List<TicketLeg> legs = TicketLeg.group(reservation.getIsRoundTrip(), tickets);

        BigDecimal base = BigDecimal.ZERO;
        BigDecimal service = BigDecimal.ZERO;
        BigDecimal seat = BigDecimal.ZERO;
        BigDecimal baggage = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        for (Ticket ticket : tickets) {
            base = base.add(ticket.getBasePrice());
            service = service.add(ticket.getServiceFee());
            seat = seat.add(ticket.getExtraFee());
            baggage = baggage.add(ticket.getBaggageFee());
            discount = discount.add(ticket.getDiscount());
        }
        BigDecimal difference = tickets.isEmpty() ? BigDecimal.ZERO
                : reservation.getTotalAmount().subtract(base.add(service).add(seat).add(baggage).subtract(discount));
        return new PaymentReview(legs, base, service, seat, baggage, discount, difference, warnings(legs, layout));
    }

    private static List<SeatWarning> warnings(List<TicketLeg> legs, Function<TripSeat, Map<String, SeatProximity.Position>> layout) {
        List<SeatWarning> warnings = new ArrayList<>();
        for (TicketLeg leg : legs) {
            var accompanied = leg.tickets().stream().filter(row -> row.companion() != null && !row.ticket().isSharingSeat()).toList();
            if (accompanied.isEmpty()) continue;
            var positions = layout.apply(leg.trip().getSeat());
            for (var row : accompanied) {
                var child = row.ticket();
                var companion = row.companion();
                var childPosition = positions.get(child.getSeatNumber());
                var companionPosition = positions.get(companion.getSeatNumber());
                boolean known = childPosition != null && companionPosition != null;
                if (!known || !childPosition.nextTo(companionPosition)) {
                    warnings.add(new SeatWarning(child.getId(), leg.returning(), child.getPassengerName(), child.getSeatNumber(),
                            companion.getPassengerName(), companion.getSeatNumber(), known));
                }
            }
        }
        return List.copyOf(warnings);
    }

    public record SeatWarning(Long ticketId, boolean returning, String child, String childSeat,
                              String companion, String companionSeat, boolean known) {
        public String message() {
            String pair = child + " (" + childSeat + ") và " + companion + " (" + companionSeat + ")";
            return known ? pair + " có chỗ không liền nhau." : "Chưa xác định được chỗ liền nhau của " + pair + " theo sơ đồ.";
        }
    }

    public boolean hasTickets() {
        return legs.stream().anyMatch(leg -> !leg.tickets().isEmpty());
    }

}
