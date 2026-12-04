package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class BookingPageService {
    private final TicketCatalogService catalog;
    private final FareAvailability availability;
    private final TicketStrategyFactory strategies;
    private final QrCodeService qrCodes;
    private final CatalogCards cards;

    public BookingPageService(TicketCatalogService catalog, FareAvailability availability, TicketStrategyFactory strategies,
                              QrCodeService qrCodes, CatalogCards cards) {
        this.catalog = catalog;
        this.availability = availability;
        this.strategies = strategies;
        this.qrCodes = qrCodes;
        this.cards = cards;
    }

    public TripSeat selectedFare(Long ticketId, Long tripId, String seatClass) {
        if (tripId != null || seatClass != null) return cards.resolve(tripId, seatClass);
        if (ticketId == null) throw new BusinessException("Vui lòng chọn chuyến và hạng vé.");
        return catalog.getTicketById(ticketId);
    }

    public List<CatalogCards.Card> returnCards(ReturnChoices choices) {
        return cards.build(choices.choices());
    }

    public ReturnChoices returnChoices(Long ticketId, LocalDate returnDate, int passengers) {
        TripInventory.checkPartySize(passengers);
        TripSeat outbound = catalog.getTicketById(ticketId);
        if (returnDate != null && returnDate.isBefore(outbound.getEffectiveDepartureTime().toLocalDate())) {
            throw new BusinessException("Vui lòng chọn ngày về từ ngày đi trở đi.");
        }
        List<TripSeat> choices = catalog.getAvailableTicketsByType(outbound.getTransportType()).stream()
                .filter(ticket -> TripInventory.isReturn(outbound, ticket, returnDate))
                .sorted(Comparator.comparing(TripSeat::getEffectiveDepartureTime)).toList();
        return new ReturnChoices(outbound, availability.availableFares(choices, 1));
    }

    public record ReturnChoices(TripSeat outbound, List<TripSeat> choices) {}

    public ReservationRequestDto newRequest(Long ticketId, int passengerCount, Long returnTicketId,
                                             LocalDate returnDate, User customer) {
        TripInventory.checkPartySize(passengerCount);
        TripSeat ticket = catalog.getTicketById(ticketId);
        ReservationRequestDto request = new ReservationRequestDto();
        request.setTicketId(ticket.getId());
        request.setRoundTrip(returnTicketId != null);
        request.setReturnTicketId(returnTicketId);
        request.setReturnDate(returnDate);
        request.setTransportType(ticket.getTransportType());
        request.setVehicleCode(ticket.getVehicleCode());
        request.setVehicleName(ticket.getVehicleName());
        request.setDeparturePlace(ticket.getDeparturePlace());
        request.setArrivalPlace(ticket.getArrivalPlace());
        request.setDepartureDate(ticket.getEffectiveDepartureTime().toLocalDate());
        request.setSeatClass(ticket.getSeatClass());
        if (customer != null) {
            request.setCustomerName(customer.getFullName());
            request.setCustomerEmail(customer.getEmail());
            request.setCustomerPhone(customer.getPhone());
        }
        for (int i = 0; i < passengerCount; i++) {
            PassengerDto passenger = new PassengerDto();
            passenger.setPassengerType(PassengerType.ADULT);
            request.getPassengers().add(passenger);
        }
        return request;
    }

    public BookingForm form(ReservationRequestDto request, boolean preselectSeats) {
        TripSeat outbound = catalog.getTicketById(request.getTicketId());
        List<TripSeat> fares = new ArrayList<>();
        fares.add(outbound);
        if (request.getReturnTicketId() != null) {
            TripSeat inbound = catalog.getTicketById(request.getReturnTicketId());
            if (!TripInventory.isReturn(outbound, inbound, request.getReturnDate())) {
                throw new BusinessException("Chuyến về không phù hợp với chiều đi hoặc ngày về.");
            }
            fares.add(inbound);
        }
        List<List<SeatOption>> legs = new ArrayList<>();
        List<Boolean> automaticAllowed = new ArrayList<>();
        Map<Long, Map<PassengerType, BookingFare>> prices = new LinkedHashMap<>();
        Map<Long, Map<PassengerType, BookingFare>> automaticPrices = new LinkedHashMap<>();
        boolean enoughSeats = request.getPassengers().size() >= 1 && request.getPassengers().size() <= 5;
        for (TripSeat fare : fares) {
            List<TripSeat> tripSeats = catalog.getTicketsByVehicle(fare.getVehicleCode(), fare.getDepartureTime())
                    .stream().filter(seat -> java.util.Objects.equals(seat.getTrip().getId(), fare.getTrip().getId())).toList();
            boolean returning = !legs.isEmpty();
            boolean byClass = returning ? request.getReturnTripId() != null : request.getTripId() != null;
            List<TripSeat> seats = TripInventory.bookingSeats(fare, tripSeats, byClass);
            List<TripSeat> available = TripInventory.available(seats);
            // The aircraft map includes other fares on this exact trip, without making them bookable.
            var matchingIds = seats.stream().map(TripSeat::getId).collect(java.util.stream.Collectors.toSet());
            var displayedSeats = !byClass && fare.getTransportType() == TransportType.AIR ? tripSeats : seats;
            legs.add(displayedSeats.stream().map(seat -> new SeatOption(seat.getId(), seat.getSeatNumber(),
                    seat.getExtraFee(), matchingIds.contains(seat.getId()), seat.getStatus() == TicketStatus.AVAILABLE)).toList());
            // Initial search has no ages yet. Recheck exact seat demand after passenger details are entered.
            enoughSeats = enoughSeats && !availability.availableFares(available, 1).isEmpty();
            var strategy = strategies.getStrategy(fare.getTransportType());
            boolean allowAuto = strategy.supportsAutomaticSeat() && TripInventory.uniformBase(seats);
            automaticAllowed.add(allowAuto);
            for (TripSeat seat : available) prices.put(seat.getId(), quotes(seat, false, strategy));
            automaticPrices.put(fare.getId(), quotes(fare, true, strategy));
            if (allowAuto) {
                if (preselectSeats) {
                    for (PassengerDto passenger : request.getPassengers()) {
                        if (returning) passenger.setReturnSeatNumber(BookingFare.AUTO_SEAT);
                        else passenger.setSeatNumber(BookingFare.AUTO_SEAT);
                    }
                }
            }
        }
        List<PassengerType> passengerTypes = outbound.getTransportType() == TransportType.AIR
                ? List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.INFANT)
                : List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.INFANT, PassengerType.STUDENT, PassengerType.SENIOR);
        return new BookingForm(outbound, fares, legs, automaticAllowed, prices, automaticPrices, enoughSeats, passengerTypes);
    }

    private Map<PassengerType, BookingFare> quotes(TripSeat ticket, boolean automatic,
                                                  com.dulich.ticketmanagement.service.strategy.TicketStrategy strategy) {
        Map<PassengerType, BookingFare> amounts = new EnumMap<>(PassengerType.class);
        for (PassengerType passenger : PassengerType.values()) {
            amounts.put(passenger, BookingFare.quote(ticket, passenger, automatic, 0, strategy));
        }
        return amounts;
    }

    public record SeatOption(Long id, String number, java.math.BigDecimal fee, boolean inFare, boolean free) {}

    public record BookingForm(TripSeat outbound, List<TripSeat> fares, List<List<SeatOption>> legs, List<Boolean> automaticAllowed,
                              Map<Long, Map<PassengerType, BookingFare>> seatPrices,
                              Map<Long, Map<PassengerType, BookingFare>> automaticPrices, boolean enoughSeats,
                              List<PassengerType> passengerTypes) {
        public List<Integer> includedBaggage() {
            return fares.stream().map(FareBenefits::includedCheckedKg).toList();
        }
    }

    public PaymentReview paymentReview(Reservation reservation) {
        return PaymentReview.from(reservation);
    }

    public List<TicketLeg> issuedLegs(Reservation reservation) {
        List<Ticket> issued = reservation.getTickets().stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.ISSUED).toList();
        for (Ticket ticket : issued) {
            String data = ticket.getQrCodeData();
            if (data != null && data.startsWith("data:image/")) continue;
            if (data == null || data.isBlank()) {
                String code = ticket.getTicketCode();
                if (code == null || code.isBlank()) continue;
                data = "ETICKET:" + code + "|RES:" + reservation.getBookingCode() + "|PAX:"
                        + ticket.getPassengerName() + "|SEAT:" + ticket.getCustomerSeatLabel();
            }
            ticket.setDisplayQrCodeData(qrCodes.generateBase64QrCode(data, 200, 200));
        }
        return TicketLeg.group(reservation.getIsRoundTrip(), issued);
    }

}
