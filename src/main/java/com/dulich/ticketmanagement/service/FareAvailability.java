package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.FarePolicy;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class FareAvailability {
    private final TicketRepository tickets;
    private final TicketStrategyFactory strategies;

    public FareAvailability(TicketRepository tickets, TicketStrategyFactory strategies) {
        this.tickets = tickets;
        this.strategies = strategies;
    }

    public List<Ticket> availableFares(List<Ticket> inventory, int passengers) {
        LocalDateTime now = LocalDateTime.now();
        List<Ticket> upcoming = inventory.stream().filter(ticket -> TripInventory.canBookAt(ticket, now)).toList();
        List<Ticket> byGroup = TripInventory.availableFares(upcoming, passengers);
        if (byGroup.stream().noneMatch(ticket -> ticket.getTransportType() == TransportType.AIR)) {
            return byGroup;
        }
        FarePolicy rules = strategies.getStrategy(TransportType.AIR).rules();
        if (byGroup.stream().noneMatch(ticket -> ticket.getTransportType() == TransportType.AIR
                && rules.limitsAdvanceSales(ticket.getEffectiveDepartureTime(), now))) {
            return byGroup;
        }

        Map<TripInventory.Trip, Long> occupied = tickets.countOccupiedAirSeatsFrom(now.plusHours(rules.getAdvanceSaleHours()))
                .stream().collect(Collectors.toMap(row -> new TripInventory.Trip(TransportType.AIR, row.getVehicleCode(),
                        row.getDepartureTime(), row.getDeparturePlace(), row.getArrivalPlace()), TicketRepository.AirOccupancy::getOccupied));
        return byGroup.stream().filter(ticket -> ticket.getTransportType() != TransportType.AIR
                || rules.hasAdvanceCapacity(ticket.getEffectiveDepartureTime(), now,
                        occupied.getOrDefault(TripInventory.Trip.of(ticket), 0L), passengers)).toList();
    }
}
