package kr.co.ticketon.admin.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.TicketCheckBlock;
import kr.co.ticketon.admin.dto.AdminTicketCheckResponse;
import kr.co.ticketon.admin.dto.AdminTicketCheckRow;
import kr.co.ticketon.admin.dto.AdminTodayEntryResponse;
import kr.co.ticketon.admin.repository.AdminTicketRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.entity.TicketStatus;
import kr.co.ticketon.ticket.service.TicketService;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 검표(현장 입장 확인).
 *
 * 연승혁 님 POST /api/tickets/scan 은 티켓 상태(ISSUED)만 보고 바로 입장 처리한다.
 * 관리자 화면에서는
 *   1) 먼저 조회해서 공연·회차·좌석·회원을 눈으로 확인하고
 *   2) 오늘 회차인지, 회차·예매가 취소되지 않았는지까지 검사한 뒤
 *   3) 입장 처리는 연승혁 님 TicketService.useByQr (5번 관리자용으로 만들어 둔 메서드)를 그대로 호출한다.
 * → 티켓 엔티티·서비스는 수정하지 않는다.
 */
@Service
@RequiredArgsConstructor
public class AdminTicketCheckService {

    private final AdminTicketRepository ticketRepository;
    private final TicketService ticketService;   // 연승혁 님 서비스 (입장 처리만 사용)

    /* QR 값 또는 티켓 번호로 조회 (입장 처리는 하지 않음) */
    @Transactional(readOnly = true)
    public AdminTicketCheckResponse check(String code) {
        String trimmed = code == null ? "" : code.trim();   // 스캐너가 앞뒤에 공백·줄바꿈을 붙이는 경우
        if (trimmed.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        AdminTicketCheckRow row = ticketRepository.findCheckRowByCode(trimmed)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        return AdminTicketCheckResponse.of(row, LocalDate.now());
    }

    /* 입장 처리 → 바뀐 상태(USED, 입장 시각)를 다시 돌려준다 */
    @Transactional
    public AdminTicketCheckResponse checkIn(Long ticketId) {

        // 1) 티켓을 잠근다 → 동시에 두 번 찍혀도 두 번째는 아래 검사에서 ALREADY_USED 로 막힘
        Ticket ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));

        // 2) 화면에서 본 정보가 아니라 지금 DB 기준으로 다시 검사 (조회 후 그사이 예매가 취소됐을 수 있음)
        AdminTicketCheckRow row = ticketRepository.findCheckRowById(ticketId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        TicketCheckBlock block = AdminTicketCheckResponse.findBlock(row, LocalDate.now());
        if (block != null) {
            throw new BusinessException(block.getErrorCode());
        }

        // 3) 입장 처리 (ISSUED → USED, used_at 기록) — 연승혁 님 메서드
        ticketService.useByQr(ticket.getQrToken());

        // 4) 바뀐 내용으로 응답 (조회 쿼리 전에 JPA 가 변경 내용을 먼저 반영함)
        AdminTicketCheckRow updated = ticketRepository.findCheckRowById(ticketId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        return AdminTicketCheckResponse.of(updated, LocalDate.now());
    }

    /*
     * 회차별 티켓 명단 (입장·미입장 모두, 취소 제외)
     * 한 줄마다 검표 조회와 같은 응답 → 화면에서 checkable 이면 바로 [입장 처리] 버튼을 보여 줄 수 있다
     */
    @Transactional(readOnly = true)
    public List<AdminTicketCheckResponse> scheduleTickets(Long scheduleId) {
        LocalDate today = LocalDate.now();
        return ticketRepository.findScheduleTicketRows(scheduleId, TicketStatus.CANCELLED)
                .stream()
                .map(row -> AdminTicketCheckResponse.of(row, today))
                .toList();
    }

    /* 오늘 회차별 입장 현황 */
    @Transactional(readOnly = true)
    public List<AdminTodayEntryResponse> todayEntries() {
        LocalDate today = LocalDate.now();
        return ticketRepository.findTodayEntries(
                today.atStartOfDay(), today.plusDays(1).atStartOfDay(),
                TicketStatus.USED, TicketStatus.CANCELLED);
    }
}