package kr.co.ticketon.notification.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import kr.co.ticketon.notification.dto.PosterRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.notification.entity.Notification;
import kr.co.ticketon.notification.entity.NotificationType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /*
     * 선호 장르 알림(팝업 종류)은 왼쪽 아래 팝업에서만 보여 준다.
     * 종 아이콘의 목록·안 읽은 수·모두 읽음은 모두 팝업 종류를 뺀다
     */

    /* 종 아이콘 알림 목록 (최신순, 팝업 종류 제외) */
    Page<Notification> findByMemberIdAndTypeNotOrderByIdDesc(Long memberId, NotificationType excluded,
                                                             Pageable pageable);

    /* 안 읽은 알림 수 (헤더 종 아이콘 숫자) */
    long countByMemberIdAndTypeNotAndReadFalse(Long memberId, NotificationType excluded);

    /* 내 알림 한 건 (다른 회원 알림이면 빈 값 → 404). 팝업 닫기도 이걸로 읽음 처리 */
    Optional<Notification> findByIdAndMemberId(Long id, Long memberId);

    /* 종 아이콘 "모두 읽음" (UPDATE 한 번) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Notification n set n.read = true
            where n.memberId = :memberId and n.read = false and n.type <> :excluded
            """)
    int markAllReadExcept(@Param("memberId") Long memberId, @Param("excluded") NotificationType excluded);

    /*
     * 팝업용: 특정 종류 알림 중 since 이후에 만든 최신 20건 (읽은 것도 포함 → 접었다 펼쳐도 다시 볼 수 있게)
     * 서비스에서 "오늘 이미 시작하는 공연"을 걸러 낸 뒤 4건만 보여 주므로 넉넉히 가져온다
     */
    List<Notification> findTop20ByMemberIdAndTypeAndCreatedAtAfterOrderByIdDesc(Long memberId, NotificationType type,
                                                                                LocalDateTime since);

    /* 팝업 "모두 닫기": 특정 종류만 모두 읽음 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Notification n set n.read = true
            where n.memberId = :memberId and n.read = false and n.type = :type
            """)
    int markAllReadOfType(@Param("memberId") Long memberId, @Param("type") NotificationType type);

    /*
     * 공연 전날 안내: 내일 회차의 확정 예매 회원에게 한 번에 INSERT (스케줄러가 하루 한 번 호출).
     * - 같은 회원·같은 공연이면 한 건만 (DISTINCT)
     * - 오늘 이미 보낸 회원은 건너뜀 (NOT EXISTS) → 서버를 재시작해서 다시 돌아도 중복 알림이 없다
     * 예매·회차·공연은 다른 팀원 테이블이라 엔티티를 거치지 않고 읽기만 하는 SQL 로 처리
     */
    @Modifying
    @Query(value = """
            INSERT INTO notification (member_id, performance_id, type, title, message, is_read, sent_at, created_at)
            SELECT DISTINCT b.member_id, ps.performance_id, 'PERFORMANCE_REMINDER', '내일 공연이 있어요',
                   CONCAT('[', p.prfnm, '] ', DATE_FORMAT(ps.start_at, '%c월 %e일 %H:%i'),
                          ' 공연입니다. 입장 전에 모바일 티켓을 확인해 주세요.'),
                   0, NOW(3), NOW(3)
            FROM booking b
            JOIN performance_schedule ps ON ps.schedule_id = b.schedule_id
            JOIN performance p ON p.mt20id = ps.performance_id
            WHERE b.status = 'CONFIRMED'
              AND ps.status <> 'CANCELLED'
              AND ps.start_at >= :from
              AND ps.start_at < :to
              AND NOT EXISTS (
                    SELECT 1 FROM notification n
                    WHERE n.member_id = b.member_id
                      AND n.performance_id = ps.performance_id
                      AND n.type = 'PERFORMANCE_REMINDER'
                      AND n.created_at >= :today)
            """, nativeQuery = true)
    int insertPerformanceReminders(@Param("from") LocalDateTime from,
                                   @Param("to") LocalDateTime to,
                                   @Param("today") LocalDateTime today);

    /*
     * 알림에 붙일 공연 정보 (공연 ID 여러 개를 한 번에).
     * - posterUrl   : performance_image 의 POSTER 중 순서(display_order)가 가장 앞선 것 (공연 상세·카드와 같은 기준)
     * - firstStartAt: 취소되지 않은 회차 중 가장 빠른 시작 시각 (선호 장르 알림의 "첫 공연"과 같은 기준)
     * 공연·회차 테이블은 다른 팀원 것이라 읽기만 한다
     */
    @Query(value = """
            SELECT p.mt20id AS performanceId,
                   (SELECT pi.image_url FROM performance_image pi
                    WHERE pi.mt20id = p.mt20id
                      AND pi.image_type = 'POSTER'
                      AND pi.image_url <> ''
                    ORDER BY pi.display_order, pi.image_id
                    LIMIT 1) AS posterUrl,
                   (SELECT MIN(ps.start_at) FROM performance_schedule ps
                    WHERE ps.performance_id = p.mt20id
                      AND ps.status <> 'CANCELLED') AS firstStartAt
            FROM performance p
            WHERE p.mt20id IN (:ids)
            """, nativeQuery = true)
    List<PosterRow> findPosters(@Param("ids") Collection<String> ids);

    /*
     * 선호 장르 공연 알림 만들기 (회원이 로그인해서 팝업을 불러올 때 그 회원 것만 호출).
     * "첫 공연이 지금 ~ 7일 뒤(D-DAY ~ D-7)인 공연" 중 이 회원의 선호 장르(member_preference)에 맞는 공연을
     * 공연마다 한 번만, 하루 최대 4건 INSERT.
     *
     * - 기간: from = 지금, until = 8일 뒤 0시 → 오늘 공연도 아직 시작 전이면 포함
     * - 첫 공연 = 취소되지 않은 회차 중 가장 빠른 시작 시각 → 이미 공연 중인 공연(첫 공연이 지난 것)은 제외
     * - KOPIS 회차는 예매 오픈 시각(booking_open_at)이 비어 있음 → 비어 있으면 "예매 가능"으로 본다
     * - 골고루 고르기: 같은 날 공연끼리 1, 2, 3… 번호(day_rank)를 매긴 뒤
     *   "각 날짜의 1번 → 각 날짜의 2번 …" 순서로 4건을 고른다 (MariaDB 10.2 이상 ROW_NUMBER)
     *   → 내일 공연 4개가 한꺼번에 오지 않고 D-1, D-3, D-5 … 처럼 여러 날짜가 섞여서 온다
     * - 하루 4건 제한: "4 - 오늘 이미 받은 개수" 번까지만 → 하루에 여러 번 로그인해도 4건을 넘지 않는다
     * - 이미 받은 공연은 NOT EXISTS 로 제외 → 남은 공연은 다음 날 이어서 보낸다
     * - 시각은 DB NOW() 대신 자바에서 넘긴 :now 를 쓴다 (DB 서버 시간대가 달라도 한국 시각으로 저장)
     *
     * 선호 장르 코드 → 공연 장르(KOPIS genrenm) 연결
     *   MUSICAL → 뮤지컬 / CONCERT → 대중음악 / PLAY → 연극
     *   CLASSIC → 서양음악(클래식), 한국음악(국악) / DANCE → 무용(서양/한국무용), 대중무용
     *   KIDS    → 아동 공연(performance.child = 'Y') / EXHIBITION(전시)은 공연 데이터가 없어 제외
     *   ※ 마이페이지 선호 장르 코드(MyPage.jsx CATEGORIES)나 KOPIS 장르 이름이 바뀌면 여기도 같이 고친다
     * 선호 장르·회원·회차·공연은 다른 팀원 테이블이라 엔티티를 거치지 않고 읽기만 하는 SQL 로 처리
     */
    @Modifying
    @Query(value = """
            INSERT INTO notification (member_id, performance_id, type, title, message, is_read, sent_at, created_at)
            SELECT r.member_id, r.performance_id, 'PREFERRED_GENRE_UPCOMING', '관심 장르 공연이 곧 시작해요',
                   CONCAT('[', r.genre_label, '] ', r.prfnm, ' 첫 공연이 ',
                          DATE_FORMAT(r.first_start, '%c월 %e일 %H:%i'), '에 시작해요. 지금 예매해 보세요.'),
                   0, :now, :now
            FROM (
                SELECT d.*,
                       ROW_NUMBER() OVER (PARTITION BY d.member_id
                                          ORDER BY d.day_rank, d.first_start, d.performance_id) AS rn
                FROM (
                    SELECT c.*,
                           ROW_NUMBER() OVER (PARTITION BY c.member_id, DATE(c.first_start)
                                              ORDER BY c.first_start, c.performance_id) AS day_rank
                    FROM (
                        SELECT mp.member_id, p.mt20id AS performance_id, p.prfnm, f.first_start,
                               MIN(CASE mp.category
                                       WHEN 'MUSICAL' THEN '뮤지컬'
                                       WHEN 'CONCERT' THEN '콘서트'
                                       WHEN 'PLAY'    THEN '연극'
                                       WHEN 'CLASSIC' THEN '클래식·오페라'
                                       WHEN 'DANCE'   THEN '무용'
                                       WHEN 'KIDS'    THEN '아동·가족'
                                   END) AS genre_label
                        FROM member_preference mp
                        JOIN member m ON m.member_id = mp.member_id AND m.status = 'ACTIVE'
                        JOIN performance p ON
                               (mp.category = 'MUSICAL' AND p.genrenm = '뮤지컬')
                            OR (mp.category = 'CONCERT' AND p.genrenm = '대중음악')
                            OR (mp.category = 'PLAY'    AND p.genrenm = '연극')
                            OR (mp.category = 'CLASSIC' AND p.genrenm IN ('서양음악(클래식)', '한국음악(국악)'))
                            OR (mp.category = 'DANCE'   AND p.genrenm IN ('무용(서양/한국무용)', '대중무용'))
                            OR (mp.category = 'KIDS'    AND p.child = 'Y')
                        JOIN (
                            SELECT performance_id, MIN(start_at) AS first_start
                            FROM performance_schedule
                            WHERE status <> 'CANCELLED'
                            GROUP BY performance_id
                        ) f ON f.performance_id = p.mt20id
                        WHERE mp.member_id = :memberId
                          AND f.first_start >= :from
                          AND f.first_start < :until
                          AND EXISTS (
                                SELECT 1 FROM performance_schedule ps
                                WHERE ps.performance_id = p.mt20id
                                  AND ps.status <> 'CANCELLED'
                                  AND ps.start_at > :now
                                  AND (ps.booking_open_at IS NULL OR ps.booking_open_at <= :now)
                                  AND (ps.booking_close_at IS NULL OR ps.booking_close_at > :now))
                          AND NOT EXISTS (
                                SELECT 1 FROM notification n
                                WHERE n.member_id = mp.member_id
                                  AND n.performance_id = p.mt20id
                                  AND n.type = 'PREFERRED_GENRE_UPCOMING')
                        GROUP BY mp.member_id, p.mt20id, p.prfnm, f.first_start
                    ) c
                ) d
            ) r
            WHERE r.rn <= 4 - (
                SELECT COUNT(*) FROM notification t
                WHERE t.member_id = r.member_id
                  AND t.type = 'PREFERRED_GENRE_UPCOMING'
                  AND t.created_at >= :today)
            """, nativeQuery = true)
    int insertPreferredGenreUpcoming(@Param("memberId") Long memberId,
                                     @Param("now") LocalDateTime now,
                                     @Param("from") LocalDateTime from,
                                     @Param("until") LocalDateTime until,
                                     @Param("today") LocalDateTime today);

    /*
     * 오래된 알림 정리 (스케줄러가 하루 한 번 호출).
     * 읽은 알림은 readBefore 이전, 안 읽은 알림은 unreadBefore 이전에 만든 것을 지운다
     */
    @Modifying
    @Query(value = """
            DELETE FROM notification
            WHERE (is_read = 1 AND created_at < :readBefore)
               OR (is_read = 0 AND created_at < :unreadBefore)
            """, nativeQuery = true)
    int deleteOld(@Param("readBefore") LocalDateTime readBefore,
                  @Param("unreadBefore") LocalDateTime unreadBefore);
}
