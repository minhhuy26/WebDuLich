package com.dulich.ticketmanagement.repository;

import com.dulich.ticketmanagement.entity.ConsultantWorkingDay;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ConsultantWorkingDayRepository extends JpaRepository<ConsultantWorkingDay, Long> {

    Optional<ConsultantWorkingDay> findByOperatorIdAndDate(long operatorId, LocalDate date);

    @EntityGraph(attributePaths = "operator")
    List<ConsultantWorkingDay> findByDateGreaterThanEqualOrderByDateAscOperatorIdAsc(LocalDate date);
}
