package kr.co.ticketon.ticket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.util.Optional;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.payment.service.BookingPort;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.entity.TicketStatus;
import kr.co.ticketon.ticket.repository.TicketRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TicketQrFlowTest {

    @Mock TicketRepository ticketRepository;
    @Mock BookingPort bookingPort;

    @Test
    void validIssuedQrCanBeUsedOnlyOnce() {
        Ticket ticket = Ticket.issue(501L);
        when(ticketRepository.findByQrToken(ticket.getQrToken())).thenReturn(Optional.of(ticket));
        TicketService service = new TicketService(ticketRepository, bookingPort);

        var scanned = service.verifyAndUseByQr(ticket.getQrToken());
        assertEquals(TicketStatus.USED.name(), scanned.status());
        assertThrows(BusinessException.class, () -> service.verifyAndUseByQr(ticket.getQrToken()));
    }

    @Test
    void cancelledTicketQrIsRejected() {
        Ticket ticket = Ticket.issue(501L);
        ticket.cancel();
        when(ticketRepository.findByQrToken(ticket.getQrToken())).thenReturn(Optional.of(ticket));
        TicketService service = new TicketService(ticketRepository, bookingPort);

        assertThrows(BusinessException.class, () -> service.verifyAndUseByQr(ticket.getQrToken()));
    }
}
