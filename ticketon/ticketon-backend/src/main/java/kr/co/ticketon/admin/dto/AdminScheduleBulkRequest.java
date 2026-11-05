package kr.co.ticketon.admin.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/*
 * 회차 일괄 등록 요청.
 * 예) 11/1 ~ 11/30, [화~금 19:30], [토·일 14:00, 18:00], 공연 150분
 * ...
 *   "runningMinutes": 150, "dryRun": true,
 * ...
 * 예매 오픈·마감은 받지 않는다 → 등록 즉시 예매 가능, 각 회차 시작 직전까지 (AdminScheduleCreateRequest 참고)
 */
public record AdminScheduleBulkRequest(

        @NotNull(message = "시작일을 입력해 주세요.")
        LocalDate fromDate,

        @NotNull(message = "종료일을 입력해 주세요.")
        LocalDate toDate,

        @NotEmpty(message = "요일·시간을 하나 이상 추가해 주세요.")
        @Size(max = 10, message = "요일·시간은 10개까지 추가할 수 있습니다.")
        List<@Valid Slot> slots,

        @NotNull(message = "공연 시간(분)을 입력해 주세요.")
        @Min(value = 10, message = "공연 시간은 10분 이상이어야 합니다.")
        @Max(value = 1440, message = "공연 시간은 1440분(24시간) 이하여야 합니다.")
        Integer runningMinutes,

        boolean dryRun,
        Map<String, Long> seatPrices
) {
    /* 요일 묶음 + 시작 시각. 예) 토·일 14:00 */
    public record Slot(
            @NotEmpty(message = "요일을 하나 이상 골라 주세요.")
            Set<DayOfWeek> days,

            @NotNull(message = "시작 시각을 입력해 주세요.")
            LocalTime startTime
    ) {
    }
}