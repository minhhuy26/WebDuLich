package com.dulich.ticketmanagement.repository;

import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    // Treat duplicate rows as one physical seat across fare classes. An occupied row wins,
    // then the oldest row wins within the same availability group.
    String CANONICAL_SEAT = """
            not exists (select d.id from Ticket d
                where d.transportType = t.transportType and d.vehicleCode = t.vehicleCode
                  and d.departureTime = t.departureTime and d.departurePlace = t.departurePlace
                  and d.arrivalPlace = t.arrivalPlace and upper(trim(d.seatNumber)) = upper(trim(t.seatNumber))
                  and ((t.status = 'AVAILABLE' and d.status <> 'AVAILABLE')
                    or (d.id < t.id and (d.status = t.status
                      or (d.status <> 'AVAILABLE' and t.status <> 'AVAILABLE')))))
            """;
    String AVAILABLE_SEAT = "t.status = 'AVAILABLE' and " + CANONICAL_SEAT;

    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE Ticket t SET t.status = :held WHERE t.id = :id AND t.status = :available")
    int claimSeat(@Param("id") Long id, @Param("available") TicketStatus available, @Param("held") TicketStatus held);

    Optional<Ticket> findByTicketCode(String ticketCode);

    List<Ticket> findByReservationId(Long reservationId);

    List<Ticket> findByTransportTypeAndStatus(TransportType transportType, TicketStatus status);

    @Query("SELECT t FROM Ticket t WHERE (:type IS NULL OR t.transportType = :type) AND "
            + AVAILABLE_SEAT + " ORDER BY t.departureTime ASC")
    List<Ticket> findAvailableSeats(@Param("type") TransportType type);

    @Query("SELECT DISTINCT t.transportType, t.departurePlace FROM Ticket t WHERE " + AVAILABLE_SEAT + " ORDER BY t.departurePlace ASC")
    List<Object[]> findDistinctAvailableDeparturesWithType();

    @Query("SELECT DISTINCT t.transportType, t.arrivalPlace FROM Ticket t WHERE " + AVAILABLE_SEAT + " ORDER BY t.arrivalPlace ASC")
    List<Object[]> findDistinctAvailableArrivalsWithType();

    @Query("SELECT t FROM Ticket t WHERE (:type IS NULL OR t.transportType = :type) " +
           "AND (cast(:departure as String) IS NULL OR LOWER(t.departurePlace) LIKE LOWER(CONCAT('%', cast(:departure as String), '%')) " +
           "     OR (cast(:departureAlt as String) IS NOT NULL AND LOWER(t.departurePlace) LIKE LOWER(CONCAT('%', cast(:departureAlt as String), '%')))) " +
           "AND (cast(:arrival as String) IS NULL OR LOWER(t.arrivalPlace) LIKE LOWER(CONCAT('%', cast(:arrival as String), '%')) " +
           "     OR (cast(:arrivalAlt as String) IS NOT NULL AND LOWER(t.arrivalPlace) LIKE LOWER(CONCAT('%', cast(:arrivalAlt as String), '%')))) " +
           "AND t.departureTime >= :startTime AND t.departureTime <= :endTime " +
           "AND " + AVAILABLE_SEAT + " ORDER BY t.departureTime ASC")
    List<Ticket> searchAvailableTickets(@Param("type") TransportType type,
                                        @Param("departure") String departure,
                                        @Param("departureAlt") String departureAlt,
                                        @Param("arrival") String arrival,
                                        @Param("arrivalAlt") String arrivalAlt,
                                        @Param("startTime") LocalDateTime startTime,
                                        @Param("endTime") LocalDateTime endTime);

    @Query("SELECT DISTINCT t.vehicleCode FROM Ticket t WHERE t.transportType = :type")
    List<String> findDistinctVehiclesByType(@Param("type") TransportType type);

    @Query("SELECT t FROM Ticket t WHERE t.vehicleCode = :vehicleCode AND t.departureTime = :depTime AND " + CANONICAL_SEAT)
    List<Ticket> findByVehicleAndDepartureTime(@Param("vehicleCode") String vehicleCode,
                                              @Param("depTime") LocalDateTime depTime);

    @Query("SELECT t.seatNumber FROM Ticket t WHERE t.vehicleCode = :vehicleCode AND t.status IN ('HELD', 'ISSUED')")
    List<String> findOccupiedSeatNumbers(@Param("vehicleCode") String vehicleCode);
}
