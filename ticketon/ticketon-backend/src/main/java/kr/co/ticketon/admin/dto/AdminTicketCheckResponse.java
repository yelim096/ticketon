package kr.co.ticketon.admin.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.StringJoiner;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.constant.TicketCheckBlock;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.ticket.entity.TicketStatus;

/*
 * 검표 화면 응답.
 * checkable = true 일 때만 [입장 처리] 버튼을 보여 준다.
 * blockReason 은 입장 불가 이유 (입장 가능하면 null) → 프런트에서 안내 문구로 바꿔 보여 줌
 */
public record AdminTicketCheckResponse(
        Long ticketId,
        String ticketNumber,
        String ticketStatus,
        LocalDateTime usedAt,
        Long bookingId,
        String bookingNumber,
        String bookingStatus,
        String memberLoginId,
        String memberNickname,
        String performanceTitle,
        Long scheduleId,
        LocalDateTime startAt,
        String scheduleStatus,
        String venueName,
        String seatLabel,
        String seatGrade,
        boolean wheelchair,
        boolean checkable,
        String blockReason
) {

    public static AdminTicketCheckResponse of(AdminTicketCheckRow row, LocalDate today) {
        TicketCheckBlock block = findBlock(row, today);
        return new AdminTicketCheckResponse(
                row.ticketId(),
                row.ticketNumber(),
                row.ticketStatus().name(),
                row.usedAt(),
                row.bookingId(),
                row.bookingNumber(),
                row.bookingStatus().name(),
                row.memberLoginId(),
                row.memberNickname(),
                row.performanceTitle(),
                row.scheduleId(),
                row.startAt(),
                row.scheduleStatus(),
                row.venueName(),
                seatLabel(row),
                row.seatGrade(),
                row.wheelchair(),
                block == null,
                block == null ? null : block.name());
    }

    /* 입장 불가 이유 (없으면 null = 입장 가능). TicketCheckBlock 에 적힌 순서대로 검사 */
    public static TicketCheckBlock findBlock(AdminTicketCheckRow row, LocalDate today) {
        if (row.ticketStatus() == TicketStatus.USED) return TicketCheckBlock.ALREADY_USED;
        if (row.ticketStatus() != TicketStatus.ISSUED) return TicketCheckBlock.TICKET_CANCELLED;
        if (row.bookingStatus() != BookingStatus.CONFIRMED) return TicketCheckBlock.BOOKING_NOT_CONFIRMED;
        if (ScheduleStatusConst.isCancelled(row.scheduleStatus())) return TicketCheckBlock.SCHEDULE_CANCELLED;
        if (!row.startAt().toLocalDate().equals(today)) return TicketCheckBlock.NOT_TODAY;
        return null;
    }

    /* "1층 A구역 3열 12번" 처럼 비어 있는 부분은 빼고 붙인다 (구역·열이 없는 공연장도 있음) */
    private static String seatLabel(AdminTicketCheckRow row) {
        StringJoiner label = new StringJoiner(" ");
        if (row.floor() != null) label.add(row.floor() + "층");
        if (hasText(row.section())) label.add(row.section());
        if (hasText(row.rowLabel())) label.add(row.rowLabel() + "열");
        if (hasText(row.seatNumber())) label.add(row.seatNumber() + "번");
        return label.toString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}