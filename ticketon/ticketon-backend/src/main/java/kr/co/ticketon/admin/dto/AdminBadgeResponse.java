package kr.co.ticketon.admin.dto;

/*
 * 관리자 사이드바 알림 숫자 (가볍게 자주 부르는 용도 → 대시보드 전체 대신 숫자 2개만).
 * - waitingInquiries: 답변 대기 문의 수 (문의 관리 메뉴)
 * - refundPending   : 예매는 취소됐는데 결제가 아직 PAID 인 건수 (예매 관리 메뉴, 대시보드 "환불 대기"와 같은 기준)
 */
public record AdminBadgeResponse(long waitingInquiries, long refundPending) {
}