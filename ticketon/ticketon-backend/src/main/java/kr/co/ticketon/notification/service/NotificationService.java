package kr.co.ticketon.notification.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.notification.dto.NotificationResponse;
import kr.co.ticketon.notification.dto.PosterRow;
import kr.co.ticketon.notification.entity.Notification;
import kr.co.ticketon.notification.entity.NotificationType;
import kr.co.ticketon.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;

/*
 * 회원 알림함 (목록·안 읽은 수·읽음 처리). 알림 "만들기"는 NotificationEventListener·스케줄러가 한다
 * (선호 장르 알림만 예외: 팝업을 불러올 때 getGenreOpenings 가 그 회원 것을 바로 만든다)
 * - 왼쪽 아래 팝업: 곧 시작하는 선호 장르 공연(POPUP_TYPE) 알림 최신 4건 (접기·펼치기)
 * - 종 아이콘: 선호 장르 알림을 뺀 나머지 알림만
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService {

    /* 종 아이콘 대신 팝업으로 보여 주는 알림 종류 */
    private static final NotificationType POPUP_TYPE = NotificationType.PREFERRED_GENRE_UPCOMING;

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final long DAYS_BEFORE = 7;   // 첫 공연 며칠 전부터 알릴지 (D-DAY ~ D-7)
    private static final int POPUP_SIZE = 4;     // 팝업에 보여 줄 최대 개수

    private final NotificationRepository notificationRepository;

    // ===== 종 아이콘 =====

    /* 목록: 선호 장르 알림(팝업 종류)을 뺀 전부 */
    public Page<NotificationResponse> getMyNotifications(Long memberId, int page, int size) {
        Page<Notification> found = notificationRepository
                .findByMemberIdAndTypeNotOrderByIdDesc(memberId, POPUP_TYPE, PageRequest.of(page, size));
        Map<String, PosterRow> infos = performanceInfosOf(found.getContent());
        return found.map(n -> NotificationResponse.from(n, infos.get(n.getPerformanceId())));
    }

    public long countUnread(Long memberId) {
        return notificationRepository.countByMemberIdAndTypeNotAndReadFalse(memberId, POPUP_TYPE);
    }

    /* 읽음 처리 (이미 읽은 알림이어도 그대로 성공). 종 아이콘·팝업 둘 다 사용 */
    @Transactional
    public void markRead(Long memberId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndMemberId(notificationId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        notification.markRead();   // 변경 감지로 UPDATE
    }

    /* 종 아이콘 "모두 읽음" (팝업 알림은 건드리지 않음). @return 이번에 읽음으로 바뀐 개수 */
    @Transactional
    public int markAllRead(Long memberId) {
        return notificationRepository.markAllReadExcept(memberId, POPUP_TYPE);
    }

    // ===== 왼쪽 아래 팝업 (곧 시작하는 선호 장르 공연) =====

    /*
     * 로그인·새로고침 때 팝업이 부른다.
     * 1) 이 회원에게 아직 안 보낸 "첫 공연이 지금 ~ D-7 인 선호 장르 공연" 알림을 먼저 만들고 (하루 최대 4건)
     *    → 오늘 공연(D-DAY)도 아직 시작 전이면 포함
     * 2) 최근 일주일 안에 만든 선호 장르 알림 중 "첫 공연이 아직 시작 전"인 것만 최신 4건 돌려준다
     *    → 공연이 시작하면 팝업에서 빠진다
     *    (읽은 것 포함, read 값으로 새 알림 구분 / firstStartAt 으로 화면에서 D-day 표시)
     * → 스케줄러를 기다리지 않고 로그인하자마자 보인다 (만드는 일이 있어서 readOnly 가 아님)
     */
    @Transactional
    public List<NotificationResponse> getGenreOpenings(Long memberId) {
        LocalDateTime now = LocalDateTime.now(ZONE);
        LocalDate today = now.toLocalDate();
        LocalDateTime untilExclusive = today.plusDays(DAYS_BEFORE + 1).atStartOfDay(); // D-7 다음 날 0시
        notificationRepository.insertPreferredGenreUpcoming(
                memberId, now, now, untilExclusive, today.atStartOfDay());   // from = 지금 (D-DAY 포함)

        List<Notification> found = notificationRepository
                .findTop20ByMemberIdAndTypeAndCreatedAtAfterOrderByIdDesc(memberId, POPUP_TYPE, now.minusDays(DAYS_BEFORE));
        Map<String, PosterRow> infos = performanceInfosOf(found);
        return found.stream()
                .map(n -> NotificationResponse.from(n, infos.get(n.getPerformanceId())))
                .filter(r -> r.firstStartAt() != null && r.firstStartAt().isAfter(now))   // 아직 시작 전인 공연만
                .limit(POPUP_SIZE)
                .toList();
    }

    /* 팝업 접기: 선호 장르 알림 모두 읽음 (접어도 목록에서는 사라지지 않음) */
    @Transactional
    public int closeGenreOpenings(Long memberId) {
        return notificationRepository.markAllReadOfType(memberId, POPUP_TYPE);
    }

    // ===== 공통 =====

    /*
     * 알림들의 공연 정보(포스터·첫 공연 시각)를 한 번의 쿼리로 가져온다 (공연 ID → 정보).
     * 알림마다 따로 조회하면 10건이면 쿼리 10번이 나가므로 모아서 IN 으로 한 번에
     */
    private Map<String, PosterRow> performanceInfosOf(List<Notification> notifications) {
        List<String> ids = notifications.stream()
                .map(Notification::getPerformanceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, PosterRow> infos = new HashMap<>();
        if (ids.isEmpty()) return infos;   // IN () 은 SQL 오류라 빈 목록이면 조회하지 않음

        for (PosterRow row : notificationRepository.findPosters(ids)) {
            infos.put(row.getPerformanceId(), row);
        }
        return infos;
    }
}