package kr.co.ticketon.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 공통 오류 코드.
 * 응답의 code 는 enum 이름 그대로, message 는 messages.properties 의 "error.{이름}" 키에서 가져온다.
 * 새 코드를 추가하면 messages.properties에도 메시지를 추가한다.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통
    INVALID_INPUT(HttpStatus.BAD_REQUEST),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    DATA_CONFLICT(HttpStatus.CONFLICT),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT),          // 같은 데이터를 동시에 고쳐 잠금·버전 충돌 (좌석 선점 경쟁 등) → 새로고침 후 재시도
    REQUEST_BUSY(HttpStatus.SERVICE_UNAVAILABLE),    // 행 잠금 대기 시간 초과 (MariaDB 1205, FOR UPDATE WAIT) → 잠시 후 재시도
 	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS), // 같은 IP 에서 짧은 시간에 너무 많이 요청 (RateLimitFilter, {0} = 다시 시도까지 초)
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE),    // 업로드 파일이 최대 크기(10MB)를 넘음
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE), // 요청 형식(Content-Type)이 맞지 않음
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

    // 인증·인가
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED),          // 액세스 토큰 만료 → 프런트는 /api/auth/refresh 호출
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED),  // 리프레시 실패 → 프런트는 로그아웃 처리
    ACCESS_DENIED(HttpStatus.FORBIDDEN),
    CSRF_TOKEN_INVALID(HttpStatus.FORBIDDEN),        // 프런트는 GET /api/auth/csrf 후 재시도
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED),
    ADMIN_LOGIN_REQUIRED(HttpStatus.FORBIDDEN),       // 회원 로그인 화면에 관리자 계정 → 관리자 로그인 이용
    CAPTCHA_REQUIRED(HttpStatus.BAD_REQUEST),
    CAPTCHA_INVALID(HttpStatus.BAD_REQUEST),
    SMS_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS),   // 서버 전체 하루 문자 발송 상한 도달 → 이메일 인증 안내

    // 회원
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND),
    MEMBER_SUSPENDED(HttpStatus.FORBIDDEN),            // 휴면 해제 요청인데 휴면 계정이 아님
    TERMS_AGREEMENT_REQUIRED(HttpStatus.BAD_REQUEST), // 가입: 필수 약관(이용약관·개인정보·만 14세)에 동의하지 않음
    DUPLICATE_ID(HttpStatus.CONFLICT),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT),
    WITHDRAWN_EMAIL_RETAINED(HttpStatus.CONFLICT),   // 탈퇴 후 1년 보관 중인 회원의 이메일 → 즉시 파기 요청 안내
    DUPLICATE_PHONE(HttpStatus.CONFLICT),            // 다른 회원이 쓰는 휴대폰 번호 (가입·번호 변경 불가)
    WITHDRAWN_PHONE_RETAINED(HttpStatus.CONFLICT),   // 탈퇴 후 1년 보관 중인 회원의 휴대폰 번호 → 즉시 파기 요청 안내
    MEMBER_NOT_WITHDRAWN(HttpStatus.BAD_REQUEST),    // 개인정보 즉시 파기: 탈퇴한 회원만 가능
    CONTACT_REQUIRED(HttpStatus.BAD_REQUEST), // 가입·비밀번호 찾기: 이메일 또는 휴대폰 중 하나로 인증해야 함
    LAST_CONTACT_REQUIRED(HttpStatus.BAD_REQUEST),   // 이메일이 없는 회원이 휴대폰 번호를 지우려 함
    ADDRESS_REQUIRED(HttpStatus.BAD_REQUEST),        // 우편번호·상세 주소만 있고 기본 주소가 없음
    RESET_INFO_MISMATCH(HttpStatus.BAD_REQUEST),     // 비밀번호 찾기: 아이디와 이메일·휴대폰이 맞지 않음
    RESET_USE_PHONE(HttpStatus.BAD_REQUEST),         // 비밀번호 찾기: 이메일이 없는 아이디 → 휴대폰 인증 안내
    RESET_USE_EMAIL(HttpStatus.BAD_REQUEST),         // 비밀번호 찾기: 휴대폰이 없는 아이디 → 이메일 인증 안내
    PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST),
    SAME_PASSWORD(HttpStatus.BAD_REQUEST),
    ADMIN_SELF_CHANGE(HttpStatus.BAD_REQUEST),       // 관리자가 자기 권한·상태를 바꾸려 함
    ADMIN_WITHDRAW_NOT_ALLOWED(HttpStatus.BAD_REQUEST), // 관리자 계정을 탈퇴 처리하려 함
    SUPER_ADMIN_FIXED(HttpStatus.BAD_REQUEST),       // 최고 관리자의 권한·상태를 바꾸려 함
    MEMBER_ALREADY_WITHDRAWN(HttpStatus.BAD_REQUEST),
    INVALID_MEMBER_STATUS(HttpStatus.BAD_REQUEST),   // 관리자 수정에서 허용하지 않는 상태(WITHDRAWN 등)
    PREFERENCE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST),

    // 이메일·문자 인증
    INVALID_VERIFICATION_TARGET(HttpStatus.BAD_REQUEST),
    VERIFICATION_PURPOSE_MISMATCH(HttpStatus.BAD_REQUEST),
    VERIFICATION_NOT_FOUND(HttpStatus.BAD_REQUEST),
    VERIFICATION_EXPIRED(HttpStatus.BAD_REQUEST),
    VERIFICATION_CODE_MISMATCH(HttpStatus.BAD_REQUEST),
    VERIFICATION_ATTEMPT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS),
    VERIFICATION_RESEND_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS),
    VERIFICATION_SEND_LIMIT(HttpStatus.TOO_MANY_REQUESTS),
    VERIFICATION_SEND_FAILED(HttpStatus.BAD_GATEWAY),
    EMAIL_VERIFICATION_REQUIRED(HttpStatus.BAD_REQUEST),
    PHONE_VERIFICATION_REQUIRED(HttpStatus.BAD_REQUEST),

    //공연
    PERFORMANCE_NOT_FOUND(HttpStatus.NOT_FOUND),
    INVALID_PERFORMANCE_PERIOD(HttpStatus.BAD_REQUEST),  // 공연 종료일이 시작일보다 앞
    VENUE_NOT_FOUND(HttpStatus.NOT_FOUND),              // 없는 공연장
    PERFORMANCE_NOT_EDITABLE(HttpStatus.BAD_REQUEST),   // KOPIS 공연은 관리자 수정 불가 (관리자 등록 TO... 만)
    PERFORMANCE_SCHEDULE_CONFLICT(HttpStatus.CONFLICT), // 등록된 회차와 맞지 않음 (기간 밖 회차 / 회차 있는데 공연장 변경)
    VENUE_PLACE_REQUIRED(HttpStatus.BAD_REQUEST),       // 세부 공연장(홀)이 있는 공연시설인데 홀을 고르지 않음
    VENUE_PLACE_INVALID(HttpStatus.BAD_REQUEST),        // 고른 홀이 그 공연시설의 홀이 아님

    // 회차 (관리자)
    SCHEDULE_NOT_FOUND(HttpStatus.NOT_FOUND),
    SCHEDULE_VENUE_REQUIRED(HttpStatus.BAD_REQUEST),     // 공연에 공연장이 없음
    INVALID_SCHEDULE_TIME(HttpStatus.BAD_REQUEST),       // 시작·종료·예매 시간 순서 오류
    SCHEDULE_TIME_OVERLAP(HttpStatus.CONFLICT),          // 같은 공연장에 시간이 겹치는 회차
    SCHEDULE_ALREADY_CANCELLED(HttpStatus.CONFLICT),     // 이미 취소된 회차
    SCHEDULE_HAS_RESERVATIONS(HttpStatus.CONFLICT),     // 예매·선점이 있어 수정·취소 불가
    SEAT_PRICE_REQUIRED(HttpStatus.BAD_REQUEST),         // 회차 좌석: 가격이 정해지지 않은 등급 ({0} = 등급 목록)
    SEAT_PRICE_INVALID(HttpStatus.BAD_REQUEST),          // 회차 좌석: 가격 범위 오류 ({0} = 등급, {1} = 최대 가격)
    SEAT_PLACE_UNKNOWN(HttpStatus.BAD_REQUEST),          // 회차 좌석: 공연시설 안 어느 홀(세부 공연장)인지 알 수 없음
    SCHEDULE_PLACE_OVERLAP(HttpStatus.CONFLICT),         // 같은 홀(세부 공연장)에 시간이 겹치는 다른 공연 회차 ({0} = 홀 이름)

    // 고객센터
    NOTICE_NOT_FOUND(HttpStatus.NOT_FOUND),
    FAQ_NOT_FOUND(HttpStatus.NOT_FOUND),
    INQUIRY_NOT_FOUND(HttpStatus.NOT_FOUND),
    INQUIRY_ACCESS_DENIED(HttpStatus.FORBIDDEN),

    // 예매
    PENDING_BOOKING_EXISTS(HttpStatus.CONFLICT),   // 결제 대기 상태인 기존 예매가 존재함
    SEAT_NOT_HOLDABLE(HttpStatus.CONFLICT),        // 이미 선점·예매된 좌석이 포함됨
    SEAT_HOLD_EXPIRED(HttpStatus.CONFLICT),        // 임시 선점 시간이 끝났거나 선점 상태가 아님
    SEAT_HELD_BY_OTHER(HttpStatus.FORBIDDEN),      // 다른 회원이 선점한 좌석
    SEAT_CAPTCHA_REQUIRED(HttpStatus.FORBIDDEN),   // 좌석 보안문자 인증 없음·세션 만료 → 보안문자 재인증
    SEAT_CAPTCHA_EXPIRED(HttpStatus.GONE),         // 보안문자 시간 만료·오답 횟수 초과
    BOOKING_CANCEL_NOT_ALLOWED(HttpStatus.CONFLICT), // 취소할 수 있는 예매 상태가 아님 (회원)
    SEAT_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST),   // 한 번에 처리할 수 있는 좌석 수 초과 ({0} = 최대 개수)
    BOOKING_NOT_OPEN(HttpStatus.CONFLICT),   // 예매 오픈 전
    BOOKING_CLOSED(HttpStatus.CONFLICT),     // 예매 종료
    SEAT_REQUEST_LIMIT(HttpStatus.TOO_MANY_REQUESTS), // 너무 잦은 요청


    // 결제
    BOOKING_NOT_PAYABLE(HttpStatus.CONFLICT),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    PAYMENT_ALREADY_PAID(HttpStatus.CONFLICT),
    INVALID_PAYMENT_STATUS(HttpStatus.CONFLICT),
    REFUND_AMOUNT_INVALID(HttpStatus.BAD_REQUEST),
    PG_REQUEST_FAILED(HttpStatus.BAD_GATEWAY),

    // 티켓
    TICKET_NOT_FOUND(HttpStatus.NOT_FOUND),
    TICKET_NOT_USABLE(HttpStatus.CONFLICT),
    TICKET_ALREADY_USED(HttpStatus.CONFLICT),
    TICKET_CHECKIN_NOT_TODAY(HttpStatus.CONFLICT),   // 검표(관리자): 오늘 회차 티켓이 아님

    // 예매 (관리자)
    BOOKING_NOT_FOUND(HttpStatus.NOT_FOUND),
    BOOKING_NOT_CANCELLABLE(HttpStatus.CONFLICT), // 예매 확정(CONFIRMED)이 아니라 관리자 취소 불가
    BOOKING_CANCEL_CLOSED(HttpStatus.CONFLICT), // 공연 당일에는 확정 예매 취소·환불 불가
    BOOKING_NOT_COMPENSABLE(HttpStatus.CONFLICT),      // 보상 포인트: 예매 확정·취소 건만 가능 (결제 대기·만료 X)
    COMPENSATION_ALREADY_GIVEN(HttpStatus.CONFLICT),   // 보상 포인트: 이 예매에 이미 지급함 (추가 지급은 확인 후 다시 요청)

    // 포인트 (관리자)
    POINT_INSUFFICIENT(HttpStatus.BAD_REQUEST),
    POINT_NOT_ENOUGH(HttpStatus.BAD_REQUEST),    // 결제에 쓸 포인트가 잔액보다 많음 (MemberPointService.use)

    // 엑셀(CSV) 다운로드 (관리자)
    EXPORT_TOO_LARGE(HttpStatus.BAD_REQUEST),  // 내려받을 건수가 너무 많음 → 기간을 줄이도록 안내 ({0} = 최대 건수)

    // 회차 일괄 등록 (관리자)
    SCHEDULE_BULK_TOO_MANY(HttpStatus.BAD_REQUEST),     // 한 번에 만들 회차가 너무 많음 ({0} = 최대 개수)

    // 공연 삭제 (관리자)
    PERFORMANCE_NOT_DELETABLE(HttpStatus.BAD_REQUEST),  // KOPIS 공연(TO 로 시작하지 않음)은 삭제 불가
    PERFORMANCE_HAS_RESERVATIONS(HttpStatus.CONFLICT);  // 예매 내역 또는 선점 중인 좌석이 있어 삭제 불가

    private final HttpStatus status;

    public String messageKey() {
        return "error." + name();
    }
}
