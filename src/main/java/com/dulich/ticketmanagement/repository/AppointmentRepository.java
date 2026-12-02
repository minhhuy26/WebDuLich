package com.dulich.ticketmanagement.repository;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    @EntityGraph(attributePaths = "assignedOperator")
    Optional<Appointment> findByAppointmentCode(String appointmentCode);

    @EntityGraph(attributePaths = "assignedOperator")
    List<Appointment> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "assignedOperator")
    List<Appointment> findByPhoneOrderByCreatedAtDesc(String phone);

    boolean existsByPhoneAndPreferredDateAndStatusIn(String phone, LocalDateTime date, List<AppointmentStatus> statuses);

    long countByStatus(AppointmentStatus status);

    long countByPreferredDateGreaterThanEqualAndPreferredDateLessThanAndStatusNot(
            LocalDateTime start, LocalDateTime end, AppointmentStatus status);

    @Query("SELECT a.preferredDate FROM Appointment a WHERE a.assignedOperator.id = :operatorId " +
           "AND a.status IN ('PENDING', 'CONFIRMED') AND a.id <> :excludedId " +
           "AND a.preferredDate >= :start AND a.preferredDate < :end")
    List<LocalDateTime> findActiveTimes(@Param("operatorId") long operatorId, @Param("excludedId") long excludedId,
                                        @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
