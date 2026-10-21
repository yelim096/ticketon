package kr.co.ticketon.global.exception;

import lombok.Getter;

/**
 * 서비스 로직에서 던지는 예외. GlobalExceptionHandler 가 공통 응답으로 바꾼다.
 *
 * <pre>
 * throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
 * throw BusinessException.withArgs(ErrorCode.VERIFICATION_CODE_MISMATCH, 3);      // 메시지의 {0} 에 들어감
 * throw BusinessException.withData(ErrorCode.LOGIN_FAILED, Map.of("captchaRequired", true)); // 응답 data 에 들어감
 * </pre>
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final transient Object data;
    private final transient Object[] args;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, null, new Object[0]);
    }

    private BusinessException(ErrorCode errorCode, Object data, Object[] args) {
        super(errorCode.name());
        this.errorCode = errorCode;
        this.data = data;
        this.args = args;
    }

    public static BusinessException withArgs(ErrorCode errorCode, Object... args) {
        return new BusinessException(errorCode, null, args);
    }

    public static BusinessException withData(ErrorCode errorCode, Object data) {
        return new BusinessException(errorCode, data, new Object[0]);
    }
}
