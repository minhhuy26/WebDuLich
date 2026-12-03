package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;

import java.math.BigDecimal;
import java.util.List;

public interface ReservationService {

    Reservation createHoldReservation(ReservationRequestDto dto, User currentUser);

    Reservation getByBookingCode(String bookingCode);

    void issueTickets(Reservation reservation, TransDetail payment);

    void rejectPayment(Reservation reservation, TransDetail payment);

    Reservation cancelReservation(String bookingCode, String reason);

    CancellationQuote quoteCancellation(Reservation reservation);

    Reservation cancelReservation(String bookingCode, String reason, String quoteVersion);

    List<Reservation> getAllReservations();

    List<Reservation> getReservationsByPhone(String phone);

    List<Reservation> getReservationsByUserId(Long userId);

    ExchangeOptions exchangeOptions(String bookingCode, boolean returning);

    ExchangeQuote quoteExchange(String bookingCode, boolean returning, long replacementId);

    ExchangeQuote exchangeTickets(String bookingCode, boolean returning, long replacementId,
                                  long previousSeatId, BigDecimal quotedAdjustment);

    ExchangeQuote exchangeTickets(String bookingCode, boolean returning, long replacementId,
                                  long previousSeatId, BigDecimal quotedAdjustment, String quoteVersion);

    record ExchangeOptions(Ticket original, int passengers, BigDecimal oldFare, List<ExchangeOption> choices) {
        public String fareLabel() { return FareBenefits.label(original.getSeat()); }
    }

    record ExchangeOption(TripSeat seat) {
        public String fareLabel() { return FareBenefits.label(seat); }
    }

    record ExchangeQuote(TripSeat replacement, long previousSeatId, BigDecimal oldFare, BigDecimal newFare,
                         BigDecimal fee, BigDecimal adjustment, long previousTicketId) {
        public String fareLabel() { return FareBenefits.label(replacement); }

        public String reviewVersion() {
            return String.join("|", Long.toString(previousTicketId), replacement.getId().toString(),
                    replacement.getSeatClass(),
                    replacement.getEffectiveDepartureTime().toString(), replacement.getEffectiveArrivalTime().toString(),
                    oldFare.stripTrailingZeros().toPlainString(), newFare.stripTrailingZeros().toPlainString(),
                    fee.stripTrailingZeros().toPlainString());
        }
    }

    void releaseExpiredHoldReservations();
}
