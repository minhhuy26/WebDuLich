package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.TicketSearchDto;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TransportType;

import java.time.LocalDateTime;
import java.util.List;

public interface TicketCatalogService {

    List<TripSeat> searchTickets(TicketSearchDto searchDto);

    TripSeat getTicketById(Long id);

    List<TripSeat> getTicketsByVehicle(String vehicleCode, LocalDateTime depTime);

    List<String> getOccupiedSeats(String vehicleCode);

    List<TripSeat> getAvailableTicketsByType(TransportType transportType);

    List<String> getAvailablePlaces(TransportType transportType, boolean isDeparture);

    boolean isExactMatchResult(TicketSearchDto searchDto, List<TripSeat> results);

    String generateConsecutiveSeat(String baseSeat, int index, TransportType transportType);
}
