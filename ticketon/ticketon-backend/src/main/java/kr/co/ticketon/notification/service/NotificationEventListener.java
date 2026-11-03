package kr.co.ticketon.notification.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import kr.co.ticketon.notification.dto.NotificationEvent;
import kr.co.ticketon.notification.entity.Notification;
import kr.co.ticketon.notification.repository.NotificationRepository;
import lombok.extern.slf4j.Slf4j;

/*
 * 알림 이벤트 → notification 저장.
 *
 * AFTER_COMMIT      : 이벤트를 보낸 작업(환불·답변·포인트)이 DB 에 확정된 "뒤에"만 실행
 *                     → 그 작업이 실패해서 롤백되면 알림도 생기지 않는다
 * fallbackExecution : 트랜잭션 밖에서 보낸 이벤트도 바로 저장
 * 새 트랜잭션        : 원래 트랜잭션은 이미 끝났으므로 TransactionTemplate(REQUIRES_NEW)로 새로 열어서 저장
 * try-catch 로 감싼 이유:
 *   AFTER_COMMIT 리스너에서 예외가 밖으로 나가면, 이미 환불까지 끝난 요청이 화면에는 500 으로 보일 수 있다.
 *   그래서 저장·커밋 중 어떤 오류가 나도 로그만 남기고 삼킨다 (알림 한 건 실패 < 환불 결과가 잘못 보이는 것)
 *   @Transactional 대신 TransactionTemplate 을 쓴 것도 커밋 시점 오류까지 이 try 안에서 잡기 위해서다.
 */
@Slf4j
@Component
public class NotificationEventListener {

    private final NotificationRepository notificationRepository;
    private final TransactionTemplate requiresNew;

    public NotificationEventListener(NotificationRepository notificationRepository,
                                     PlatformTransactionManager transactionManager) {
        this.notificationRepository = notificationRepository;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handle(NotificationEvent event) {
        if (event.memberId() == null) return;
        try {
            requiresNew.executeWithoutResult(status -> notificationRepository.save(Notification.of(
                    event.memberId(), event.performanceId(), event.type(), event.title(), event.message())));
        } catch (RuntimeException e) {
            log.warn("알림 저장 실패 memberId={} type={}: {}", event.memberId(), event.type(), e.getMessage());
        }
    }
}