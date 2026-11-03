package kr.co.ticketon.booking.cancel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Component;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;

@Component
public class BookingCancellationPolicy {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    // 관람일까지 남은 일수 기준 수수료율(%)
    private static final int FEE_RATE_7_TO_4_DAYS = 20;
    private static final int FEE_RATE_3_TO_1_DAYS = 30;

    private final ScheduleRepository scheduleRepository;

    public BookingCancellationPolicy(ScheduleRepository scheduleRepository) {
        this.scheduleRepository = scheduleRepository;
    }

    /** 관람일 당일이거나 이미 지났으면 확정 예매를 취소·환불할 수 없다. */
    public void requireNotPerformanceDate(Long scheduleId) {
        if (daysUntilPerformance(scheduleId) <= 0) {
            throw new BusinessException(ErrorCode.BOOKING_CANCEL_CLOSED);
        }
    }

    /** 확정 예매 취소 수수료 = 결제 금액 × 수수료율 (원 단위 반올림). */
    public BigDecimal calculateCancelFee(Long scheduleId, BigDecimal paidAmount) {
        long days = daysUntilPerformance(scheduleId);
        if (days <= 0) {
            throw new BusinessException(ErrorCode.BOOKING_CANCEL_CLOSED);
        }

        int rate;
        if (days >= 8) {
            rate = 0;
        } else if (days >= 4) {
            rate = FEE_RATE_7_TO_4_DAYS;
        } else {
            rate = FEE_RATE_3_TO_1_DAYS;
        }

        BigDecimal base = paidAmount == null ? BigDecimal.ZERO : paidAmount;
        return base.multiply(BigDecimal.valueOf(rate))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
    }

    /** 오늘(서울 기준)부터 관람일까지 남은 일수. 당일이면 0, 지났으면 음수. */
    private long daysUntilPerformance(Long scheduleId) {
        PerformanceSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));

        LocalDate performanceDate = schedule.getStartAt().toLocalDate();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        return ChronoUnit.DAYS.between(today, performanceDate);
    }
}
