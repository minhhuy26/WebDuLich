package com.dulich.ticketmanagement.repository;

import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransDetailRepository extends JpaRepository<TransDetail, Long> {

    Optional<TransDetail> findByPaymentCode(String paymentCode);

    List<TransDetail> findByReservationIdOrderByTransactionTimeDesc(Long reservationId);

    List<TransDetail> findByPaymentStatusOrderByTransactionTimeDesc(PaymentStatus status);

    @Query(value = """
            SELECT td FROM TransDetail td JOIN FETCH td.reservation r
            WHERE r.user.id = :ownerId ORDER BY td.transactionTime DESC, td.id DESC
            """, countQuery = "SELECT COUNT(td) FROM TransDetail td WHERE td.reservation.user.id = :ownerId")
    Page<TransDetail> findCustomerHistory(long ownerId, Pageable pageable);

    @Query("SELECT td FROM TransDetail td JOIN FETCH td.reservation ORDER BY td.transactionTime DESC")
    List<TransDetail> findAllWithReservation();
}
