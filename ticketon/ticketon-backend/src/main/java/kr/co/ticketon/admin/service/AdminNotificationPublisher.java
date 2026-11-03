package kr.co.ticketon.admin.service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.notification.dto.NotificationEvent;
import kr.co.ticketon.notification.entity.NotificationType;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/*
 * 관리자 작업 → 회원 알림 문구를 만들어 이벤트로 보낸다.
 * 문구를 한 곳에 모아 두면 서비스 코드에는 "알림 보내기" 한 줄만 남고, 문구를 고칠 때 이 파일만 보면 된다.
 * 실제 저장은 NotificationEventListener 가 원래 작업이 커밋된 뒤에 한다 (실패해도 원래 작업은 그대로)
 *
 * 모든 메서드를 try-catch 로 감싼 이유:
 *   이 메서드들은 취소·환불·포인트 트랜잭션 "안에서" 불린다. 문구를 만들다 예외가 나면(회차 조회 실패 등)
 *   그 트랜잭션 전체가 롤백되는데, 예매 취소는 이미 PG 환불이 나간 뒤라 "돈은 환불됐는데 예매는 그대로"가 된다.
 *   알림 한 건 실패가 환불·취소를 되돌리면 안 되므로 로그만 남기고 넘어간다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminNotificationPublisher {

    private static final DateTimeFormatter SHOW_TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

    private final ApplicationEventPublisher publisher;
    private final AdminScheduleRepository scheduleRepository;

    /*
     * 확정 예매 취소·환불 알림
     * @param scheduleReason 회차 취소로 인한 취소면 사유(회원에게 보여 줄 문구), 관리자 개별 취소면 null
     *                       (개별 취소 사유는 "고객 요청(전화 접수)"처럼 내부 메모일 수 있어서 회원에게 보내지 않는다)
     */
    public void bookingCancelled(Booking booking, BigDecimal refundAmount, String scheduleReason) {
        try {
            PerformanceSchedule schedule = findSchedule(booking.getScheduleId());
            boolean bySchedule = scheduleReason != null;

            StringBuilder message = new StringBuilder()
                    .append(showText(schedule))
                    .append(" 예매(").append(booking.getBookingNumber()).append(")가 취소되었습니다.");
            if (bySchedule) {
                message.append(" 사유: ").append(scheduleReason).append('.');
            }
            if (refundAmount != null && refundAmount.signum() > 0) {   // 포인트로만 결제했으면 환불할 결제 금액이 없음
                message.append(" 결제 금액 ").append(won(refundAmount)).append("은 결제 수단으로 환불됩니다.");
            }
            if (booking.getPointUsed() != null && booking.getPointUsed().signum() > 0) {
                message.append(" 사용하신 포인트 ").append(point(booking.getPointUsed())).append("도 돌려드렸습니다.");
            }

            publisher.publishEvent(new NotificationEvent(
                    booking.getMember().getId(),
                    bySchedule ? NotificationType.SCHEDULE_CANCELLED : NotificationType.BOOKING_CANCELLED,
                    bySchedule ? "공연 회차가 취소되었어요" : "예매가 취소되었어요",
                    message.toString(),
                    performanceIdOf(schedule)));
        } catch (RuntimeException e) {
            log.warn("취소 알림 만들기 실패 bookingId={}: {}", booking.getBookingId(), e.getMessage());
        }
    }

    /* 회차 취소로 결제 대기(결제 전) 예매가 취소됨 */
    public void pendingBookingCancelledBySchedule(Booking booking, String scheduleReason) {
        try {
            PerformanceSchedule schedule = findSchedule(booking.getScheduleId());
            String message = showText(schedule) + " 회차가 취소되어 결제 전 예매(" + booking.getBookingNumber()
                    + ")가 취소되었습니다. 사유: " + scheduleReason + ". 결제된 금액은 없습니다.";

            publisher.publishEvent(new NotificationEvent(
                    booking.getMember().getId(), NotificationType.SCHEDULE_CANCELLED,
                    "공연 회차가 취소되었어요", message, performanceIdOf(schedule)));
        } catch (RuntimeException e) {
            log.warn("회차 취소 알림 만들기 실패 bookingId={}: {}", booking.getBookingId(), e.getMessage());
        }
    }

    /* 관리자 포인트 지급(보상 포함)·회수 */
    public void pointChanged(Long memberId, long delta, String reason) {
        try {
            boolean grant = delta > 0;
            String message = grant
                    ? "포인트 " + point(BigDecimal.valueOf(delta)) + "가 지급되었습니다. 사유: " + reason
                    : "포인트 " + point(BigDecimal.valueOf(-delta)) + "가 차감되었습니다. 사유: " + reason;

            publisher.publishEvent(NotificationEvent.of(
                    memberId,
                    grant ? NotificationType.POINT_GRANTED : NotificationType.POINT_REVOKED,
                    grant ? "포인트가 지급되었어요" : "포인트가 차감되었어요",
                    message));
        } catch (RuntimeException e) {
            log.warn("포인트 알림 만들기 실패 memberId={}: {}", memberId, e.getMessage());
        }
    }

    // ===================== 내부 메서드 =====================

    private PerformanceSchedule findSchedule(Long scheduleId) {
        List<PerformanceSchedule> found = scheduleRepository.findWithPerformanceByIdIn(List.of(scheduleId));
        return found.isEmpty() ? null : found.get(0);
    }

    /* '[뮤지컬 오늘의 무대] 11월 10일 19:30 회차' (회차를 못 찾으면 '공연') */
    private static String showText(PerformanceSchedule schedule) {
        if (schedule == null) return "공연";
        return "[" + schedule.getPerformance().getPrfnm() + "] " + schedule.getStartAt().format(SHOW_TIME) + " 회차";
    }

    private static String performanceIdOf(PerformanceSchedule schedule) {
        return schedule == null ? null : schedule.getPerformance().getPerformanceId();
    }

    private static String won(BigDecimal value) {
        return String.format("%,d원", value == null ? 0L : value.longValue());
    }

    private static String point(BigDecimal value) {
        return String.format("%,dP", value == null ? 0L : value.longValue());
    }
}