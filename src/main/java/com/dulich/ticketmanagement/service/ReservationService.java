package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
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

    List<Reservation> getAllReservations();

    List<Reservation> getReservationsByPhone(String phone);

    List<Reservation> getReservationsByUserId(Long userId);

    List<Ticket> exchangeOptions(String bookingCode, boolean returning);

    ExchangeQuote quoteExchange(String bookingCode, boolean returning, long replacementId);

    ExchangeQuote exchangeTickets(String bookingCode, boolean returning, long replacementId,
                                  long previousSeatId, BigDecimal quotedAdjustment);

    record ExchangeQuote(Ticket replacement, long previousSeatId, BigDecimal oldFare, BigDecimal newFare,
                         BigDecimal fee, BigDecimal adjustment) {}

    void releaseExpiredHoldReservations();
}
