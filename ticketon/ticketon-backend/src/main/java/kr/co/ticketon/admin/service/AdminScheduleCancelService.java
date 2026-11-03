package kr.co.ticketon.admin.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.dto.AdminBookingCancelRequest;
import kr.co.ticketon.admin.dto.AdminScheduleCancelPreview;
import kr.co.ticketon.admin.dto.AdminScheduleCancelRequest;
import kr.co.ticketon.admin.dto.AdminScheduleCancelResponse;
import kr.co.ticketon.admin.dto.AdminScheduleCancelResponse.Failure;
import kr.co.ticketon.admin.repository.AdminScheduleCancelRepository;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.exception.ErrorMessageResolver;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.payment.service.PaymentService;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.ticket.entity.TicketStatus;
import lombok.extern.slf4j.Slf4j;

/*
 * 예매가 있는 회차 취소 (주최측 사정 등) → 예매 전체 전액 환불.
 * 1단계 (트랜잭션 1개): 판매 중지
 *    - 회차 상태 CANCELLED
 *    - 결제 대기(PENDING) 예매 → 결제 취소 + 예매 취소 (아직 돈이 나가지 않았으므로 바로 처리)
 *    - 판매 가능·선점 좌석 → BLOCKED   ⇒ 이 시점부터 새 선점·예매가 들어올 수 없다
 * 2단계 (예매마다 트랜잭션 1개씩): 확정 예매 환불
 *    - 관리자 예매 취소(AdminBookingCancelService.cancel)를 수수료 0원으로 그대로 호출
 *    - 환불로 풀린 좌석(AVAILABLE)은 같은 트랜잭션 안에서 바로 BLOCKED → 잠깐이라도 팔리는 틈이 없음
 *    - PG 환불은 되돌릴 수 없어서 전체를 한 트랜잭션으로 묶지 않는다.
 *      한 건이 실패해도(이미 입장한 티켓, PG 오류 등) 나머지는 계속 처리하고, 실패 목록을 돌려준다
 * 다시 호출하면(이미 CANCELLED 회차) 남은 확정 예매만 다시 환불한다 → 화면의 [다시 시도]
 * 회원 알림: 취소된 예매마다 "공연 회차가 취소되었어요" (트랜잭션이 커밋된 예매만 알림이 감)
 *
 * 예매·결제·티켓 엔티티는 다른 팀원 것 → 기존 메서드(취소·환불·결제 취소)만 호출한다
 */
@Slf4j
@Service
public class AdminScheduleCancelService {

    private static final String REASON_PREFIX = "[회차 취소] ";
    private static final String CANCELLED_BY_ADMIN = "ADMIN";

    private final AdminScheduleRepository scheduleRepository;
    private final AdminScheduleCancelRepository cancelRepository;
    private final AdminScheduleSeatService scheduleSeatService;
    private final AdminBookingCancelService bookingCancelService;
    private final PaymentService paymentService;               // 연승혁 님 (결제 전 취소만 사용)
    private final ErrorMessageResolver errorMessageResolver;
    private final TransactionTemplate transaction;
    private final AdminNotificationPublisher notificationPublisher;   // 회원 알림 (커밋 뒤 저장)

    public AdminScheduleCancelService(AdminScheduleRepository scheduleRepository,
                                      AdminScheduleCancelRepository cancelRepository,
                                      AdminScheduleSeatService scheduleSeatService,
                                      AdminBookingCancelService bookingCancelService,
                                      PaymentService paymentService,
                                      ErrorMessageResolver errorMessageResolver,
                                      PlatformTransactionManager transactionManager,
                                      AdminNotificationPublisher notificationPublisher) {
        this.scheduleRepository = scheduleRepository;
        this.cancelRepository = cancelRepository;
        this.scheduleSeatService = scheduleSeatService;
        this.bookingCancelService = bookingCancelService;
        this.paymentService = paymentService;
        this.errorMessageResolver = errorMessageResolver;
        this.transaction = new TransactionTemplate(transactionManager);
        this.notificationPublisher = notificationPublisher;
    }

    // ===================== 취소 전 확인 =====================

    @Transactional(readOnly = true)
    public AdminScheduleCancelPreview preview(Long scheduleId) {
        PerformanceSchedule schedule = findSchedule(scheduleId);
        return new AdminScheduleCancelPreview(
                scheduleId,
                schedule.getStatus(),
                cancelRepository.countByScheduleAndStatus(scheduleId, BookingStatus.CONFIRMED),
                cancelRepository.sumPaidAmount(scheduleId, BookingStatus.CONFIRMED, PaymentStatus.PAID),
                cancelRepository.countByScheduleAndStatus(scheduleId, BookingStatus.PENDING),
                cancelRepository.countBookingsWithUsedTicket(scheduleId, BookingStatus.CONFIRMED, TicketStatus.USED));
    }

    // ===================== 취소 + 일괄 환불 =====================

    /* 트랜잭션을 단계별로 직접 나누므로 이 메서드 자체에는 @Transactional 을 붙이지 않는다 */
    public AdminScheduleCancelResponse cancelWithRefund(Long scheduleId, AdminScheduleCancelRequest request) {
        String noticeReason = request.reason().trim();   // 회원 알림에 보여 줄 사유
        String reason = REASON_PREFIX + noticeReason;    // 결제 취소 사유 (PG·관리 기록용)

        // 1단계: 판매 중지 (회차 취소 + 결제 대기 예매 취소 + 좌석 BLOCKED)
        Integer pendingCancelled = transaction.execute(status -> stopSales(scheduleId, noticeReason));

        // 2단계: 확정 예매 하나씩 전액 환불
        List<Long> confirmedIds = cancelRepository.findIdsByScheduleAndStatus(scheduleId, BookingStatus.CONFIRMED);
        List<Failure> failures = new ArrayList<>();
        int refunded = 0;

        for (Long bookingId : confirmedIds) {
            try {
                transaction.executeWithoutResult(status -> {
                    bookingCancelService.cancel(bookingId, new AdminBookingCancelRequest(reason, BigDecimal.ZERO), noticeReason);
                    scheduleSeatService.blockSeats(scheduleId);   // 환불로 풀린 좌석을 같은 트랜잭션에서 다시 막음
                });
                refunded++;
            } catch (BusinessException e) {
                failures.add(new Failure(bookingId, errorMessageResolver.resolve(e.getErrorCode(), e.getArgs())));
            } catch (RuntimeException e) {
                log.error("회차 {} 취소 중 예매 {} 환불 실패", scheduleId, bookingId, e);
                failures.add(new Failure(bookingId, errorMessageResolver.resolve(ErrorCode.INTERNAL_ERROR)));
            }
        }

        return new AdminScheduleCancelResponse(
                scheduleId, pendingCancelled == null ? 0 : pendingCancelled, refunded, failures);
    }

    // ===================== 내부 메서드 =====================

    /* 1단계. @return 취소한 결제 대기 예매 수 */
    private int stopSales(Long scheduleId, String noticeReason) {
        PerformanceSchedule schedule = findSchedule(scheduleId);
        if (!ScheduleStatusConst.isCancelled(schedule.getStatus())) {
            scheduleRepository.cancel(scheduleId, ScheduleStatusConst.CANCELLED);
        }

        // 결제 대기 예매: 결제 기록 취소 → 예매 취소 (회원이 결제 화면에 있었다면 결제 승인이 "결제할 수 없는 예매"로 막힘)
        List<Booking> pending = cancelRepository.findByScheduleAndStatusForUpdate(scheduleId, BookingStatus.PENDING);
        for (Booking booking : pending) {
            paymentService.cancelBeforePay(booking.getBookingId());
            booking.cancel(CANCELLED_BY_ADMIN, BigDecimal.ZERO);
            notificationPublisher.pendingBookingCancelledBySchedule(booking, noticeReason);   // 결제 전 예매 회원에게 알림
        }

        // 판매 가능 + 선점(결제 대기 예매의 좌석 포함) → BLOCKED
        scheduleSeatService.blockSeats(scheduleId);
        return pending.size();
    }

    private PerformanceSchedule findSchedule(Long scheduleId) {
        return scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }
}