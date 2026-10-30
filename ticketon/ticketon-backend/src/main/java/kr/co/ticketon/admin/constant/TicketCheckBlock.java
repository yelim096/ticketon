package kr.co.ticketon.admin.constant;

import kr.co.ticketon.global.exception.ErrorCode;

/*
 * 검표(입장 확인) 때 "입장 불가"인 이유.
 * 조회 화면에는 이 이름을 그대로 내려 주고(프런트가 안내 문구로 바꿈),
 * 입장 처리 요청 때는 errorCode 로 바꿔서 예외를 던진다.
 *
 * 순서 = 검사 순서. 같은 티켓을 두 번 찍는 경우가 가장 흔하므로 ALREADY_USED 를 맨 앞에 둔다.
 */
public enum TicketCheckBlock {

    ALREADY_USED(ErrorCode.TICKET_ALREADY_USED),          // 이미 입장한 티켓
    TICKET_CANCELLED(ErrorCode.TICKET_NOT_USABLE),        // 취소된 티켓 (예매 취소·환불)
    BOOKING_NOT_CONFIRMED(ErrorCode.TICKET_NOT_USABLE),   // 예매가 확정 상태가 아님
    SCHEDULE_CANCELLED(ErrorCode.TICKET_NOT_USABLE),      // 회차가 취소됨
    NOT_TODAY(ErrorCode.TICKET_CHECKIN_NOT_TODAY);        // 오늘 회차가 아님

    private final ErrorCode errorCode;

    TicketCheckBlock(ErrorCode errorCode) {
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}