package com.dulich.ticketmanagement.repository;
import com.dulich.ticketmanagement.entity.Ticket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import java.util.List;
public interface TicketRepository extends JpaRepository<Ticket,Long>{
    Optional<Ticket> findByTicketCode(String code);

    @Query("""
            SELECT t FROM Ticket t JOIN FETCH t.passenger p JOIN FETCH p.reservation
            JOIN FETCH t.seat s JOIN FETCH s.trip
            WHERE t.cancellation.state = 'PENDING'
            ORDER BY t.cancellation.requestedAt, t.id
            """)
    List<Ticket> findPendingCancellations();

    @Query(value = """
            SELECT t FROM Ticket t JOIN FETCH t.previousTicket previous
            JOIN FETCH t.passenger p JOIN FETCH p.reservation r
            WHERE r.user.id = :ownerId AND previous.passenger = p
              AND previous.ticketCode IS NOT NULL AND t.ticketCode IS NOT NULL
            ORDER BY t.createdAt DESC, t.id DESC
            """, countQuery = """
            SELECT COUNT(t) FROM Ticket t JOIN t.previousTicket previous
            WHERE t.passenger.reservation.user.id = :ownerId AND previous.passenger = t.passenger
              AND previous.ticketCode IS NOT NULL AND t.ticketCode IS NOT NULL
            """)
    Page<Ticket> findCustomerExchanges(long ownerId, Pageable pageable);
}
