package kr.co.ticketon.ticket.repository;

import kr.co.ticketon.ticket.entity.Ticket;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findByBookingSeatIdIn(Collection<Long> bookingSeatIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.bookingSeatId in :bookingSeatIds")
    List<Ticket> findByBookingSeatIdInForUpdate(@Param("bookingSeatIds") Collection<Long> bookingSeatIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Ticket> findByQrToken(String qrToken);
    boolean existsByBookingSeatId(Long bookingSeatId);
    boolean existsByTicketNumber(String ticketNumber);
}
