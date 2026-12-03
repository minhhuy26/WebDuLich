package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class FareAvailability {
    private final TripSeatRepository tickets;
    private final TicketStrategyFactory strategies;

    public FareAvailability(TripSeatRepository tickets, TicketStrategyFactory strategies) {
        this.tickets = tickets;
        this.strategies = strategies;
    }

    public List<TripSeat> availableFares(List<TripSeat> inventory, int passengers) {
        LocalDateTime now = LocalDateTime.now();
        List<TripSeat> upcoming = inventory.stream().filter(ticket -> strategies.getStrategy(ticket.getTransportType()).canBookAt(ticket, now)).toList();
        List<TripSeat> byGroup = TripInventory.availableFares(upcoming, passengers);
        Map<TripInventory.Trip,Long> occupied=new java.util.HashMap<>();
        byGroup.stream().map(TripSeat::getTransportType).distinct().forEach(type ->
                strategies.getStrategy(type).occupancyRequiredFrom(now).ifPresent(since ->
                        tickets.countOccupiedSeatsFrom(type,since).forEach(row -> occupied.put(
                                new TripInventory.Trip(type,row.getVehicleCode(),row.getDepartureTime(),row.getDeparturePlace(),row.getArrivalPlace()),row.getOccupied()))));
        return byGroup.stream().filter(ticket -> strategies.getStrategy(ticket.getTransportType()).hasCapacity(
                ticket,now,occupied.getOrDefault(TripInventory.Trip.of(ticket),0L),passengers)).toList();
    }
}
