package com.dulich.ticketmanagement.repository;
import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.entity.enums.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.*;
import java.util.*;
public interface TripSeatRepository extends JpaRepository<TripSeat,Long>{
 String FREE="NOT EXISTS (SELECT v.id FROM Ticket v WHERE v.seat=t AND v.accompanyingTicket IS NULL AND v.status IN ('HELD','ISSUED'))";
 String DEPARTS_FROM="COALESCE(t.trip.revisedDepartureTime,t.trip.departureTime)>=:since";
 @Query("SELECT t FROM TripSeat t WHERE (:type IS NULL OR t.trip.transportType=:type) AND "+DEPARTS_FROM+" AND "+FREE+" ORDER BY COALESCE(t.trip.revisedDepartureTime,t.trip.departureTime)")
 List<TripSeat> findAvailableSeats(@Param("type") TransportType type, @Param("since") LocalDateTime since);
 @Query("SELECT t FROM TripSeat t JOIN FETCH t.trip WHERE (:type IS NULL OR t.trip.transportType=:type) ORDER BY t.id")
 List<TripSeat> findInventoryByType(@Param("type") TransportType type);
 @Query("SELECT t FROM TripSeat t WHERE t.trip.vehicleCode=:code AND t.trip.departureTime=:time ORDER BY t.id")
 List<TripSeat> findByVehicleAndDepartureTime(@Param("code") String code,@Param("time") LocalDateTime time);
 @Query("SELECT DISTINCT t FROM TripSeat t JOIN FETCH t.trip LEFT JOIN FETCH t.tickets WHERE t.trip.id IN :tripIds")
 List<TripSeat> findCabins(@Param("tripIds") Collection<Long> tripIds);
 Optional<TripSeat> findFirstByTrip_IdAndSeatClassOrderByIdAsc(Long tripId,String seatClass);
 @Query("SELECT trip FROM Trip trip WHERE trip.transportType=:type AND trip.id<>:currentId "
         + "AND LOWER(trip.departurePlace) LIKE LOWER(:origin) AND LOWER(trip.arrivalPlace) LIKE LOWER(:destination) "
         + "AND COALESCE(trip.revisedDepartureTime,trip.departureTime) BETWEEN :earliest AND :latest "
         + "AND EXISTS (SELECT t.id FROM TripSeat t WHERE t.trip=trip AND t.seatClass=:fare AND "+FREE+")")
 List<Trip> findTripsWithAvailableFare(@Param("type") TransportType type,@Param("currentId") Long currentId,
         @Param("origin") String origin,@Param("destination") String destination,@Param("fare") String fare,
         @Param("earliest") LocalDateTime earliest,@Param("latest") LocalDateTime latest);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("SELECT t FROM TripSeat t WHERE t.trip.vehicleCode=:code AND t.trip.departureTime=:departure AND t.trip.transportType=:type AND t.trip.departurePlace=:origin AND t.trip.arrivalPlace=:destination ORDER BY t.id")
 List<TripSeat> lockTripSeats(@Param("code") String code,@Param("departure") LocalDateTime departure,@Param("type") TransportType type,@Param("origin") String origin,@Param("destination") String destination);
 default List<TripSeat> lockTripSeats(TravelItem trip){return lockTripSeats(trip.getVehicleCode(),trip.getDepartureTime(),trip.getTransportType(),trip.getDeparturePlace(),trip.getArrivalPlace());}
 default List<TripSeat> searchAvailableTickets(TransportType type,String from,String fromAlt,String to,String toAlt,LocalDateTime start,LocalDateTime end){return searchAvailableByPatterns(type,pattern(from),pattern(fromAlt==null?from:fromAlt),pattern(to),pattern(toAlt==null?to:toAlt),start,end);}
 private static String pattern(String term){return term==null?"%":"%"+term+"%";}
 @Query("SELECT t FROM TripSeat t WHERE (:type IS NULL OR t.trip.transportType=:type) AND (LOWER(t.trip.departurePlace) LIKE LOWER(:departure) OR LOWER(t.trip.departurePlace) LIKE LOWER(:departureAlt)) AND (LOWER(t.trip.arrivalPlace) LIKE LOWER(:arrival) OR LOWER(t.trip.arrivalPlace) LIKE LOWER(:arrivalAlt)) AND COALESCE(t.trip.revisedDepartureTime,t.trip.departureTime)>=:startTime AND COALESCE(t.trip.revisedDepartureTime,t.trip.departureTime)<=:endTime AND "+FREE+" ORDER BY COALESCE(t.trip.revisedDepartureTime,t.trip.departureTime)")
 List<TripSeat> searchAvailableByPatterns(@Param("type") TransportType type,@Param("departure") String departure,@Param("departureAlt") String departureAlt,@Param("arrival") String arrival,@Param("arrivalAlt") String arrivalAlt,@Param("startTime") LocalDateTime start,@Param("endTime") LocalDateTime end);
 @Query("SELECT DISTINCT t.trip.transportType,t.trip.departurePlace FROM TripSeat t WHERE "+DEPARTS_FROM+" AND "+FREE+" ORDER BY t.trip.departurePlace")
 List<Object[]> findDistinctAvailableDeparturesWithType(@Param("since") LocalDateTime since);
 @Query("SELECT DISTINCT t.trip.transportType,t.trip.arrivalPlace FROM TripSeat t WHERE "+DEPARTS_FROM+" AND "+FREE+" ORDER BY t.trip.arrivalPlace")
 List<Object[]> findDistinctAvailableArrivalsWithType(@Param("since") LocalDateTime since);
 @Query("SELECT DISTINCT t.trip.vehicleCode FROM TripSeat t WHERE t.trip.transportType=:type")
 List<String> findDistinctVehiclesByType(@Param("type") TransportType type);
 @Query("SELECT v.seat.trip.vehicleCode AS vehicleCode,v.seat.trip.departureTime AS departureTime,v.seat.trip.departurePlace AS departurePlace,v.seat.trip.arrivalPlace AS arrivalPlace,COUNT(v.id) AS occupied FROM Ticket v WHERE v.seat.trip.transportType=:type AND v.accompanyingTicket IS NULL AND v.status IN ('HELD','ISSUED') AND COALESCE(v.seat.trip.revisedDepartureTime,v.seat.trip.departureTime)>=:since GROUP BY v.seat.trip.vehicleCode,v.seat.trip.departureTime,v.seat.trip.departurePlace,v.seat.trip.arrivalPlace")
 List<TripOccupancy> countOccupiedSeatsFrom(@Param("type") TransportType type,@Param("since") LocalDateTime since);
 @Query("SELECT v.seat.seatNumber FROM Ticket v WHERE v.seat.trip.vehicleCode=:code AND v.accompanyingTicket IS NULL AND v.status IN ('HELD','ISSUED')")
 List<String> findOccupiedSeatNumbers(@Param("code") String code);
 interface TripOccupancy{String getVehicleCode();LocalDateTime getDepartureTime();String getDeparturePlace();String getArrivalPlace();long getOccupied();}
}
