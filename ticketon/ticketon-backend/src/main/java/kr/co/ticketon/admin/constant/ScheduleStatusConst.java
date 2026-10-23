package kr.co.ticketon.admin.constant;


/*
 * 회차 상태 값.
 * PerformanceSchedule.status가 String이라 오타 방지를 위해 상수로 모아 두기 위한 클래스 입니다.
 ※ 통합 후 enum으로 바꾸기로 하면 이 클래스는 지우고 enum을 사용 예정.
 */
public final class ScheduleStatusConst {

    public static final String SCHEDULED = "SCHEDULED"; // 정상 (예매 가능 여부는 booking_open_at/close_at으로 판단)
    public static final String CANCELLED = "CANCELLED"; // 관리자 취소

    private ScheduleStatusConst() {
    }

    public static boolean isCancelled(String status) {
        return CANCELLED.equals(status);
    }
}