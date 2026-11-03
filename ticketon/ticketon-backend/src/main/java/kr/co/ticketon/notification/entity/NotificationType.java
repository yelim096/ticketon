package kr.co.ticketon.notification.entity;

/*
 * 알림 종류 (notification.type, VARCHAR 30).
 * link: 회원이 알림을 눌렀을 때 이동할 화면 (프론트가 종류별로 주소를 따로 갖지 않게 서버가 내려준다)
 */
public enum NotificationType {

    BOOKING_CANCELLED("/mypage"),          // 관리자가 예매를 취소·환불함
    SCHEDULE_CANCELLED("/mypage"),         // 회차(공연)가 취소되어 예매가 취소됨
    INQUIRY_ANSWERED("/support/inquiries"),// 1:1 문의 답변 등록·수정
    POINT_GRANTED("/mypage"),              // 관리자 포인트 지급·예매 보상
    POINT_REVOKED("/mypage"),              // 관리자 포인트 회수
    PERFORMANCE_REMINDER("/tickets"),      // 공연 전날 안내 (스케줄러)
    PREFERRED_GENRE_UPCOMING("/performances/"); // 선호 장르 공연 첫 공연 일주일 전 (왼쪽 아래 팝업) → 그 공연 상세로

    private final String link;

    NotificationType(String link) {
        this.link = link;
    }

    public String getLink() {
        return link;
    }

    /*
     * 실제로 이동할 주소.
     * 주소가 "/" 로 끝나는 종류(공연 상세처럼 ID 가 붙어야 하는 화면)는 공연 ID 를 뒤에 붙인다.
     * 공연 ID 가 없으면 공연 목록으로
     */
    public String linkFor(String performanceId) {
        if (!link.endsWith("/")) return link;
        return performanceId == null ? "/performances" : link + performanceId;
    }
}