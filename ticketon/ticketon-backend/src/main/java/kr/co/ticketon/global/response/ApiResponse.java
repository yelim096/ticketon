package kr.co.ticketon.global.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 모든 API 의 공통 응답 형식. (수업 예제 jpa/util/ResponseDTO 와 같은 Lombok 구성)
 *
 * <pre>
 * 성공: { "success": true,  "code": "SUCCESS",       "message": null, "data": { ... } }
 * 실패: { "success": false, "code": "LOGIN_FAILED",  "message": "이메일 또는 ...", "data": null 또는 추가 정보 }
 * 검증: { "success": false, "code": "INVALID_INPUT", "message": "입력값을 확인해 주세요.",
 *         "data": { "email": "올바른 이메일 형식이 아닙니다.", "password": "..." } }
 * </pre>
 *
 * 프런트는 HTTP 상태코드 + code 로 분기하고, message 는 사용자에게 그대로 보여준다.
 */
@Builder        // 빌더 패턴을 제공해주는 어노테이션
@NoArgsConstructor  // 기본 생성자
@AllArgsConstructor // 모든 필드를 가지고 있는 생성자
@Data           // Getter, Setter, toString(), equals(), hashCode()
public class ApiResponse<T> {

    public static final String SUCCESS_CODE = "SUCCESS";

    private boolean success;
    private String code;
    private String message;
    private T data;

    public static <T> ApiResponse<T> ok(T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .code(SUCCESS_CODE)
                .data(data)
                .build();
    }

    public static ApiResponse<Void> ok() {
        return ok(null);
    }

    public static <T> ApiResponse<T> error(String code, String message, T data) {
        return ApiResponse.<T>builder()
                .success(false)
                .code(code)
                .message(message)
                .data(data)
                .build();
    }
}
