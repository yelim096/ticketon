package kr.co.ticketon.ticket.repository;

import kr.co.ticketon.ticket.entity.Ticket;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findByBookingSeatIdIn(Collection<Long> bookingSeatIds);
    boolean existsByBookingSeatId(Long bookingSeatId);
    java.util.Optional<Ticket> findByQrToken(String qrToken);
}
