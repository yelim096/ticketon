package kr.co.ticketon.admin.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * 예) 11/1 ~ 11/30, [화~금 19:30], [토·일 14:00, 18:00], 공연 150분, 예매 오픈 10/30 14:00, 공연 1시간 전 마감
 * {
 *   "fromDate": "2026-11-01", "toDate": "2026-11-30",
 *   "slots": [ { "days": ["TUESDAY","WEDNESDAY","THURSDAY","FRIDAY"], "startTime": "19:30" },
 *              { "days": ["SATURDAY","SUNDAY"], "startTime": "14:00" },
 *              { "days": ["SATURDAY","SUNDAY"], "startTime": "18:00" } ],
 *   "runningMinutes": 150, "bookingOpenAt": "2026-10-30T14:00", "closeMinutesBefore": 60, "dryRun": true,
 *   "seatPrices": { "VIP": 150000, "R": 120000 }
 * }
 * dryRun=true 면 저장하지 않고 "만들어질 회차 / 건너뛸 날"만 돌려준다 (미리보기)
 * seatPrices: 좌석 등급별 가격 (선택, 모든 회차 같음) — AdminScheduleCreateRequest.seatPrices 와 같은 규칙
 *   비우거나 일부만 보내면 공연 가격 안내(pcseguidance)에서 읽은 가격을 쓰고, 그래도 없는 등급이 있으면 등록 불가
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

        @NotNull(message = "예매 오픈 일시를 입력해 주세요.")
        LocalDateTime bookingOpenAt,

        @NotNull(message = "예매 마감(공연 몇 분 전)을 입력해 주세요.")
        @Min(value = 0, message = "예매 마감은 0분 이상이어야 합니다.")
        @Max(value = 10080, message = "예매 마감은 공연 7일(10080분) 전까지만 정할 수 있습니다.")
        Integer closeMinutesBefore,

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