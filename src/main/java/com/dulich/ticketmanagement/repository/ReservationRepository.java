package com.dulich.ticketmanagement.repository;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE Reservation r SET r.status = :next WHERE r.id = :id AND r.status = :expected")
    int transition(@Param("id") Long id, @Param("expected") ReservationStatus expected,
                   @Param("next") ReservationStatus next);

    Optional<Reservation> findByBookingCode(String bookingCode);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.bookingCode = :code")
    Optional<Reservation> lockByBookingCode(@Param("code") String bookingCode);

    @Query("SELECT r FROM Reservation r LEFT JOIN FETCH r.tickets WHERE r.bookingCode = :code")
    Optional<Reservation> findByBookingCodeWithTickets(@Param("code") String code);

    List<Reservation> findByCustomerPhoneOrderByCreatedAtDesc(String customerPhone);

    List<Reservation> findByCustomerEmailOrderByCreatedAtDesc(String customerEmail);

    List<Reservation> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Reservation> findByStatusOrderByCreatedAtDesc(ReservationStatus status);

    List<Reservation> findByTransportTypeOrderByCreatedAtDesc(TransportType transportType);

    @Query("""
            SELECT r FROM Reservation r WHERE r.status = :status
              AND (r.holdExpiresAt <= :now OR r.departureDate <= :now OR EXISTS (
                SELECT t.id FROM Ticket t WHERE t.reservation = r
                  AND COALESCE(t.revisedDepartureTime, t.departureTime) <= :now
              ))
            """)
    List<Reservation> findExpiredReservations(@Param("status") ReservationStatus status, @Param("now") LocalDateTime now);

    @Query("SELECT r FROM Reservation r LEFT JOIN FETCH r.tickets LEFT JOIN FETCH r.user ORDER BY r.createdAt DESC")
    List<Reservation> findAllWithDetails();

    @Query("SELECT COUNT(r) FROM Reservation r WHERE r.status = :status")
    long countByStatus(@Param("status") ReservationStatus status);

    @Query("SELECT COALESCE(SUM(r.totalAmount), 0) FROM Reservation r WHERE r.status = 'CONFIRMED'")
    java.math.BigDecimal calculateTotalRevenue();

    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE Reservation r SET r.consultationStatus = 'CANCELLED' WHERE r.status = 'CANCELLED' " +
           "AND r.hasConsultation = true AND r.consultationStatus IN ('PENDING', 'CONFIRMED')")
    int cancelOpenConsultationsOnCancelledReservations();

    List<Reservation> findByHasConsultationTrueOrderByCreatedAtDesc();

    List<Reservation> findByHasConsultationTrueAndConsultationStatusOrderByCreatedAtDesc(AppointmentStatus status);

    List<Reservation> findByHasConsultationTrueAndCustomerPhoneOrderByCreatedAtDesc(String customerPhone);

    long countByHasConsultationTrue();

    long countByHasConsultationTrueAndConsultationStatus(AppointmentStatus status);

    @Query("SELECT COUNT(r) FROM Reservation r WHERE r.hasConsultation = true " +
           "AND r.consultationStatus IN ('PENDING', 'CONFIRMED', 'COMPLETED') AND r.status NOT IN ('CANCELLED', 'EXPIRED') " +
           "AND r.consultationDate >= :startDate AND r.consultationDate < :endDate")
    long countConsultationsOnDate(@Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    @Query("SELECT r.consultationDate FROM Reservation r WHERE r.assignedConsultant.id = :operatorId " +
           "AND r.hasConsultation = true AND r.consultationStatus IN ('PENDING', 'CONFIRMED') " +
           "AND r.status NOT IN ('CANCELLED', 'EXPIRED') AND r.id <> :excludedId " +
           "AND r.consultationDate >= :start AND r.consultationDate < :end")
    List<LocalDateTime> findActiveConsultationTimes(@Param("operatorId") long operatorId,
                                                    @Param("excludedId") long excludedId,
                                                    @Param("start") LocalDateTime start,
                                                    @Param("end") LocalDateTime end);
}
