package kr.co.ticketon.admin.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/*
 * 포인트 적립·사용 이력 (point_history 테이블, 확정 DB에 이미 있음).
 *
 * 아직 이 테이블을 쓰는 엔티티가 팀에 없어서 관리자 쪽에서 먼저 만든다.
 * 회원·예매와는 연관관계 없이 ID 값만 갖는다 (Payment 가 bookingId 만 갖는 것과 같은 방식)
 * → 다른 팀원 엔티티(Member, Booking)를 고치지 않아도 된다.
 *
 * amount 는 부호를 붙여 저장: 지급 +1000, 회수 -1000
 * balance_after 는 이 변경이 끝난 뒤의 잔액
 */
@Entity
@Table(name = "point_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "point_history_id")
    private Long pointHistoryId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    // 예매와 관련된 적립·사용일 때만 값이 있음 (관리자 지급·회수는 null)
    @Column(name = "booking_id")
    private Long bookingId;

    @Column(name = "type", nullable = false, length = 20)
    private String type;

    @Column(name = "amount", nullable = false)
    private Long amount;

    @Column(name = "balance_after", nullable = false)
    private Long balanceAfter;

    @Column(name = "description", length = 300)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;


    /* 관리자 지급·회수 이력 */
    public static PointHistory byAdmin(Long memberId, String type, long amount, long balanceAfter, String description) {
        PointHistory history = new PointHistory();
        history.memberId = memberId;
        history.type = type;
        history.amount = amount;
        history.balanceAfter = balanceAfter;
        history.description = description;
        history.createdAt = LocalDateTime.now();
        return history;
    }

    /* 관리자가 예매 건에 대해 지급한 보상 (좌석 파손 등). type 은 ADMIN_GRANT 그대로, booking_id 로 어떤 예매 보상인지 구분 */
    public static PointHistory byAdminForBooking(Long memberId, Long bookingId, String type, long amount,
                                                 long balanceAfter, String description) {
        PointHistory history = byAdmin(memberId, type, amount, balanceAfter, description);
        history.bookingId = bookingId;
        return history;
    }
}