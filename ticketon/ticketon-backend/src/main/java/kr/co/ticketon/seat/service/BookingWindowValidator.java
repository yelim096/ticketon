package kr.co.ticketon.seat.service;

import java.time.LocalDateTime;
import java.sql.Timestamp;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;

/** 회차의 예매 가능 시간(오픈~종료) 안인지 확인한다. */
@Component
public class BookingWindowValidator {

    private final JdbcTemplate jdbcTemplate;

    public BookingWindowValidator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void validate(Long scheduleId) {
        List<LocalDateTime[]> rows = jdbcTemplate.query(
                "SELECT booking_open_at, booking_close_at, start_at "
                        + "FROM performance_schedule WHERE schedule_id = ?",
                (rs, i) -> new LocalDateTime[]{
                        toLdt(rs.getTimestamp("booking_open_at")),
                        toLdt(rs.getTimestamp("booking_close_at")),
                        toLdt(rs.getTimestamp("start_at"))
                },
                scheduleId);

        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND);
        }

        LocalDateTime openAt = rows.get(0)[0];
        LocalDateTime closeAt = rows.get(0)[1];
        LocalDateTime startAt = rows.get(0)[2];
        LocalDateTime now = LocalDateTime.now();

        // 예매 오픈 시각이 설정된 회차만 검사 (현재는 전부 NULL)
        if (openAt != null && now.isBefore(openAt)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_OPEN);
        }
        // 예매 마감 시각이 설정된 회차만 검사
        if (closeAt != null && now.isAfter(closeAt)) {
            throw new BusinessException(ErrorCode.BOOKING_CLOSED);
        }
        // 공연 시작 이후에는 예매 불가
        if (startAt != null && !now.isBefore(startAt)) {
            throw new BusinessException(ErrorCode.BOOKING_CLOSED);
        }
    }

    private static LocalDateTime toLdt(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }
}