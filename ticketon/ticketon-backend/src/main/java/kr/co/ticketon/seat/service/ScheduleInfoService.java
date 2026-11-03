package kr.co.ticketon.seat.service;

import java.sql.Timestamp;
import java.util.List;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import kr.co.ticketon.seat.dto.ScheduleInfoResponse;
import kr.co.ticketon.seat.dto.ScheduleInfoResponse.ScheduleOption;

/** 좌석 선택 화면에 보여 줄 공연명·일정, 같은 공연의 다른 회차 목록. */
@Service
public class ScheduleInfoService {

    private final JdbcTemplate jdbcTemplate;

    public ScheduleInfoService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ScheduleInfoResponse getInfo(Long scheduleId) {
        var rows = jdbcTemplate.query("""
                SELECT ps.performance_id, p.prfnm, v.fcltynm, ps.start_at
                FROM performance_schedule ps
                JOIN performance p ON p.mt20id = ps.performance_id
                JOIN venue v ON v.mt10id = ps.venue_id
                WHERE ps.schedule_id = ?
                """, (rs, rowNum) -> new Object[] {
                rs.getString("performance_id"),
                rs.getString("prfnm"),
                rs.getString("fcltynm"),
                rs.getTimestamp("start_at")
        }, scheduleId);

        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND);
        }
        Object[] row = rows.get(0);
        String performanceId = (String) row[0];

        // 같은 공연의 앞으로 남은 회차 (현재 회차는 지났더라도 항상 포함)
        List<ScheduleOption> options = jdbcTemplate.query("""
                SELECT schedule_id, start_at
                FROM performance_schedule
                WHERE performance_id = ?
                  AND (start_at > NOW() OR schedule_id = ?)
                ORDER BY start_at
                """, (rs, rowNum) -> new ScheduleOption(
                rs.getLong("schedule_id"),
                rs.getTimestamp("start_at").toLocalDateTime()
        ), performanceId, scheduleId);

        Timestamp startAt = (Timestamp) row[3];
        return new ScheduleInfoResponse(
                scheduleId, performanceId, (String) row[1], (String) row[2],
                startAt == null ? null : startAt.toLocalDateTime(), options);
    }
}