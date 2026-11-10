package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.entity.AdminSeatBlock;

/*
 * 좌석 판매 중지 사유 저장·삭제.
 * "실제로 BLOCKED 가 된 좌석만" 저장하고 "BLOCKED 가 풀린 좌석만" 지우려고 schedule_seat 상태를 조건으로 건다
 *   → 그 사이 회원이 먼저 선점해서 건너뛴 좌석(skipped)에는 사유가 남지 않는다
 * INSERT ... SELECT / INSERT IGNORE 는 JPQL 로 못 써서 네이티브 쿼리 (좌석 1000개도 쿼리 1번)
 */
public interface AdminSeatBlockRepository extends JpaRepository<AdminSeatBlock, Long> {

    /*
     * 판매 중지 직후: 요청한 좌석 중 지금 BLOCKED 인 좌석에 사유 저장.
     * INSERT IGNORE → 이미 사유가 있는 좌석(예전에 막아 둔 좌석)은 원래 사유를 그대로 둔다
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO admin_seat_block (schedule_seat_id, reason, blocked_by, blocked_at)
            SELECT ss.schedule_seat_id, :reason, :adminId, :now
            FROM schedule_seat ss
            WHERE ss.schedule_id = :scheduleId
              AND ss.schedule_seat_id IN (:seatIds)
              AND ss.status = 'BLOCKED'
            """, nativeQuery = true)
    int saveReasons(@Param("scheduleId") Long scheduleId,
                    @Param("seatIds") Collection<Long> seatIds,
                    @Param("reason") String reason,
                    @Param("adminId") Long adminId,
                    @Param("now") LocalDateTime now);

    /* 판매 재개 직후: 요청한 좌석 중 이제 BLOCKED 가 아닌 좌석의 사유 삭제 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            DELETE b FROM admin_seat_block b
            JOIN schedule_seat ss ON ss.schedule_seat_id = b.schedule_seat_id
            WHERE ss.schedule_id = :scheduleId
              AND b.schedule_seat_id IN (:seatIds)
              AND ss.status <> 'BLOCKED'
            """, nativeQuery = true)
    int deleteReasons(@Param("scheduleId") Long scheduleId,
                      @Param("seatIds") Collection<Long> seatIds);
}