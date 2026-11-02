package kr.co.ticketon.admin.constant;

/*
 * 의심 예매 사유 (관리자 의심 예매 모니터링).
 * 기준값(threshold)을 여기 한 곳에 모아 둔다 → 기준을 바꿀 때 이 파일만 고치면 됨
 * 화면에 보여줄 이름·설명도 서버가 같이 내려줘서 프런트에 기준이 두 번 적히지 않게 한다
 */
public enum SuspiciousType {

    MANY_BOOKINGS("다량 예매", 10, "조회 기간에 예매 시도가 {0}건 이상"),
    REPEAT_CANCEL("취소·미결제 반복", 5, "회원이 직접 취소하거나 결제하지 않아 만료된 예매가 {0}건 이상"),
    SEAT_OVER_LIMIT("한 회차 좌석 과다", 5, "한 회차에서 결제 대기·확정 좌석을 {0}석 이상 보유 (1회 예매 최대 4석)"),
    BURST("짧은 시간 연속 예매", 4, "10분 안에 예매 시도가 {0}건 이상");

    private final String label;
    private final int threshold;
    private final String description;

    SuspiciousType(String label, int threshold, String description) {
        this.label = label;
        this.threshold = threshold;
        this.description = description;
    }

    public String getLabel() {
        return label;
    }

    public int getThreshold() {
        return threshold;
    }

    /* "{0}" 자리에 기준값을 넣은 설명 */
    public String getDescription() {
        return description.replace("{0}", String.valueOf(threshold));
    }

    /* 이 값이 기준 이상인지 */
    public boolean isOver(long value) {
        return value >= threshold;
    }
}