package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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

    public BookingPageService(TicketCatalogService catalog, FareAvailability availability, TicketStrategyFactory strategies,
                              QrCodeService qrCodes) {
        this.catalog = catalog;
        this.availability = availability;
        this.strategies = strategies;
        this.qrCodes = qrCodes;
    }

    public ReturnChoices returnChoices(Long ticketId, LocalDate returnDate, int passengers) {
        TripInventory.checkPartySize(passengers);
        Ticket outbound = catalog.getTicketById(ticketId);
        List<Ticket> choices = catalog.getAvailableTicketsByType(outbound.getTransportType()).stream()
                .filter(ticket -> TripInventory.isReturn(outbound, ticket, returnDate))
                .sorted(Comparator.comparing(Ticket::getEffectiveDepartureTime)).toList();
        return new ReturnChoices(outbound, availability.availableFares(choices, passengers));
    }

    public record ReturnChoices(Ticket outbound, List<Ticket> choices) {}

    public ReservationRequestDto newRequest(Long ticketId, int passengerCount, Long returnTicketId,
                                             LocalDate returnDate, User customer) {
        TripInventory.checkPartySize(passengerCount);
        Ticket ticket = catalog.getTicketById(ticketId);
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
            if (i == 0 && customer != null) passenger.setFullName(customer.getFullName());
            request.getPassengers().add(passenger);
        }
        return request;
    }

    public BookingForm form(ReservationRequestDto request, boolean preselectSeats) {
        Ticket outbound = catalog.getTicketById(request.getTicketId());
        List<Ticket> fares = new ArrayList<>();
        fares.add(outbound);
        if (request.getReturnTicketId() != null) {
            Ticket inbound = catalog.getTicketById(request.getReturnTicketId());
            if (!TripInventory.isReturn(outbound, inbound, request.getReturnDate())) {
                throw new BusinessException("Chuyến về không phù hợp với chiều đi hoặc ngày về.");
            }
            fares.add(inbound);
        }
        List<List<Ticket>> legs = new ArrayList<>();
        Map<Long, Map<PassengerType, BigDecimal>> prices = new LinkedHashMap<>();
        int partySize = request.getPassengers().size();
        boolean enoughSeats = partySize >= 1 && partySize <= 5;
        for (Ticket fare : fares) {
            List<Ticket> seats = TripInventory.seats(fare, catalog.getTicketsByVehicle(fare.getVehicleCode(), fare.getDepartureTime()));
            List<Ticket> available = TripInventory.available(seats);
            boolean returning = !legs.isEmpty();
            legs.add(seats);
            enoughSeats = enoughSeats && !availability.availableFares(available, partySize).isEmpty();
            var strategy = strategies.getStrategy(fare.getTransportType());
            for (Ticket seat : available) {
                Map<PassengerType, BigDecimal> amounts = new EnumMap<>(PassengerType.class);
                for (PassengerType type : PassengerType.values()) {
                    amounts.put(type, strategy.calculatePrice(seat, type, seat.getExtraFee()));
                }
                prices.put(seat.getId(), amounts);
            }
            if (preselectSeats) {
                for (int i = 0; i < Math.min(partySize, available.size()); i++) {
                    String number = available.get(i).getSeatNumber();
                    PassengerDto passenger = request.getPassengers().get(i);
                    if (returning) passenger.setReturnSeatNumber(number);
                    else passenger.setSeatNumber(number);
                }
            }
        }
        List<PassengerType> passengerTypes = outbound.getTransportType() == TransportType.AIR
                ? List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.INFANT)
                : List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.STUDENT, PassengerType.SENIOR);
        return new BookingForm(outbound, fares, legs, prices, enoughSeats, passengerTypes);
    }

    public record BookingForm(Ticket outbound, List<Ticket> fares, List<List<Ticket>> legs,
                              Map<Long, Map<PassengerType, BigDecimal>> seatPrices, boolean enoughSeats,
                              List<PassengerType> passengerTypes) {}

    public void renderLegacyTicketQrCodes(Reservation reservation) {
        if (reservation.getTickets() == null) return;
        for (Ticket ticket : reservation.getTickets()) {
            String data = ticket.getQrCodeData();
            if (ticket.getStatus() == TicketStatus.ISSUED && (data == null || !data.startsWith("data:image"))) {
                String payload = data != null && !data.isEmpty() ? data : "ETICKET:" + ticket.getTicketCode()
                        + "|RES:" + reservation.getBookingCode() + "|PAX:" + ticket.getPassengerName() + "|SEAT:" + ticket.getSeatNumber();
                ticket.setQrCodeData(qrCodes.generateBase64QrCode(payload, 200, 200));
            }
        }
    }

    public ExchangeAvailability exchangeAvailability(Reservation reservation, boolean customer, LocalDateTime now) {
        boolean allowed = customer && reservation.getStatus() == ReservationStatus.CONFIRMED
                && reservation.getTransDetails().stream().noneMatch(transaction ->
                        transaction.getPaymentStatus() == PaymentStatus.SUCCESS && transaction.getPaymentCode().matches("VNP[0-9]+"));
        if (!allowed) return new ExchangeAvailability(false, false);
        return new ExchangeAvailability(
                reservation.getTickets().stream().anyMatch(ticket -> !reservation.isReturnTicket(ticket) && ticket.getEffectiveDepartureTime().isAfter(now)),
                reservation.getTickets().stream().anyMatch(ticket -> reservation.isReturnTicket(ticket) && ticket.getEffectiveDepartureTime().isAfter(now)));
    }

    public record ExchangeAvailability(boolean outbound, boolean returning) {}
}
