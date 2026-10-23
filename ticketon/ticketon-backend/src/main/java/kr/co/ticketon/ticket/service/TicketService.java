package kr.co.ticketon.ticket.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.service.BookingPort;
import kr.co.ticketon.ticket.dto.TicketResponse;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.repository.TicketRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final BookingPort bookingPort;

    /** 좌석 1개당 티켓 1장. 중복 발급 방지(결제 재시도 대비). */
    @Transactional
    public void issueTickets(List<Long> bookingSeatIds) {
        for (Long id : bookingSeatIds) {
            if (!ticketRepository.existsByBookingSeatId(id)) {
                ticketRepository.save(Ticket.issue(id));
            }
        }
    }

    @Transactional
    public void cancelTickets(List<Long> bookingSeatIds) {
        ticketRepository.findByBookingSeatIdIn(bookingSeatIds).forEach(Ticket::cancel);
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> findMyTickets(Long memberId) {
        List<Long> seatIds = bookingPort.getPaidBookingSeatIdsByMember(memberId);
        return ticketRepository.findByBookingSeatIdIn(seatIds).stream().map(TicketResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse findOne(Long ticketId, Long memberId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        // 본인 티켓인지 검증
        if (!bookingPort.getPaidBookingSeatIdsByMember(memberId).contains(ticket.getBookingSeatId())) {
            throw new BusinessException(ErrorCode.TICKET_NOT_FOUND); // 남의 티켓은 없는 것으로 처리
        }
        return TicketResponse.from(ticket);
    }

    /** 현장 입장 처리(관리자/스태프용, 5번과 협의) */
    @Transactional
    public void useByQr(String qrToken) {
        Ticket ticket = ticketRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        ticket.use();
    }

    @Transactional
    public TicketResponse verifyAndUseByQr(String qrToken) {
        Ticket ticket = ticketRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        ticket.use();
        return TicketResponse.from(ticket);
    }
}
