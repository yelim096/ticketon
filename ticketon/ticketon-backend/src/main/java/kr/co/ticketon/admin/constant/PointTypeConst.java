package kr.co.ticketon.admin.constant;

/*
 * point_history.type 값.
 * point_history.type 은 CHECK 제약이 없는 VARCHAR 이고, 나중에 결제(사용·환불 복구) 쪽에서도
 * 다른 값(USE, REFUND 등)을 쓸 수 있어서 enum 대신 문자열 상수로 둔다.
 * (enum 으로 읽으면 모르는 값이 들어왔을 때 조회 자체가 실패하기 때문)
 */
public final class PointTypeConst {

    public static final String ADMIN_GRANT = "ADMIN_GRANT";   // 관리자 지급 (+)
    public static final String ADMIN_REVOKE = "ADMIN_REVOKE"; // 관리자 회수 (-)

    private PointTypeConst() {
    }
}