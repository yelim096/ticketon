package kr.co.ticketon.booking.cancel;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.stereotype.Component;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;

@Component
public class BookingCancellationPolicy {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    private final ScheduleRepository scheduleRepository;

    public BookingCancellationPolicy(ScheduleRepository scheduleRepository) {
        this.scheduleRepository = scheduleRepository;
    }

    /** Paid bookings cannot be cancelled or refunded on the performance date. */
    public void requireNotPerformanceDate(Long scheduleId) {
        PerformanceSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));

        LocalDate performanceDate = schedule.getStartAt().toLocalDate();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (today.equals(performanceDate)) {
            throw new BusinessException(ErrorCode.BOOKING_CANCEL_CLOSED);
        }
    }
}
