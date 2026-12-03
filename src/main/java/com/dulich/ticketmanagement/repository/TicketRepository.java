package com.dulich.ticketmanagement.repository;
import com.dulich.ticketmanagement.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface TicketRepository extends JpaRepository<Ticket,Long>{
    Optional<Ticket> findByTicketCode(String code);
}
