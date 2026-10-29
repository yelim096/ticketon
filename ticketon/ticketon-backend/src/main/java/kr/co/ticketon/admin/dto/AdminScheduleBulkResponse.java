package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;
import java.util.List;

/*
 * 회차 일괄 등록 결과 (미리보기·실제 등록 같은 형식).
 * - created: 만들어질(만들어진) 회차. 미리보기면 scheduleId 가 null
 * - skipped: 건너뛴 날짜와 이유 (지난 시간, 기존 회차와 겹침 등)
 */
public record AdminScheduleBulkResponse(
        boolean dryRun,
        int createdCount,
        int skippedCount,
        List<Item> created,
        List<Skipped> skipped
) {
    public record Item(Long scheduleId, LocalDateTime startAt, LocalDateTime endAt,
                       LocalDateTime bookingOpenAt, LocalDateTime bookingCloseAt) {
    }

    public record Skipped(LocalDateTime startAt, String reason) {
    }

    public static AdminScheduleBulkResponse of(boolean dryRun, List<Item> created, List<Skipped> skipped) {
        return new AdminScheduleBulkResponse(dryRun, created.size(), skipped.size(), created, skipped);
    }
}