package kr.co.ticketon.global.exception;

import java.util.LinkedHashMap;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestCookieException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 컨트롤러에서 발생한 예외를 공통 응답(ApiResponse)으로 바꾼다.
 * (필터 단계의 인증 실패는 global.security 의 EntryPoint / AccessDeniedHandler 가 처리)
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final ErrorMessageResolver messageResolver;

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Object>> handleBusiness(BusinessException e) {
        return build(e.getErrorCode(), e.getData(), e.getArgs());
    }

    /**
     * ResponseStatusException: 코드 정의 없이 상태코드와 메시지만으로 간단히 던질 때.
     * 예) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "공연을 찾을 수 없습니다.");
     * 응답 code 는 HTTP 상태 이름(NOT_FOUND 등), message 는 reason.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Object>> handleResponseStatus(ResponseStatusException e) {
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        String code = status != null ? status.name() : String.valueOf(e.getStatusCode().value());
        String message = e.getReason() != null ? e.getReason() : messageResolver.resolve(ErrorCode.INTERNAL_ERROR);
        return ResponseEntity.status(e.getStatusCode()).body(ApiResponse.error(code, message, null));
    }

    /**
     * @Valid @RequestBody 검증 실패 → 필드별 오류 { "필드명": "메시지" } (수업 예제 jpa·myapp GlobalExceptionHandler 방식)
     * LinkedHashMap: DTO 에서 검사한 순서대로 담는다.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleInvalidBody(MethodArgumentNotValidException e) {
        LinkedHashMap<String, String> errors = new LinkedHashMap<>();

        e.getBindingResult()
                .getFieldErrors()
                .forEach(error -> {
                    errors.putIfAbsent(error.getField(), error.getDefaultMessage());
                });
        return build(ErrorCode.INVALID_INPUT, errors);
    }

    /** @RequestParam, List<@Valid ...> 본문 등 메서드 파라미터 검증 실패 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Object>> handleInvalidParameter(HandlerMethodValidationException e) {
        LinkedHashMap<String, String> errors = new LinkedHashMap<>();

        e.getParameterValidationResults()
                .forEach(result -> result.getResolvableErrors()
                        .forEach(error -> {
                            errors.putIfAbsent(fieldName(result), error.getDefaultMessage());
                        }));
        return build(ErrorCode.INVALID_INPUT, errors);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MissingRequestCookieException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiResponse<Object>> handleBadRequest(Exception e) {
        log.debug("잘못된 요청: {}", e.getMessage());
        return build(ErrorCode.INVALID_INPUT, null);
    }

    /**
     * 파일 업로드 요청 오류 → 400 (이전에는 500 "서버 오류"로 나가 원인을 알 수 없었다)
     * - MissingServletRequestPartException: multipart 요청에 file 파트가 없음
     * - MultipartException: multipart 형식이 아님·본문 파싱 실패 (크기 초과는 아래 handleFileTooLarge)
     */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<ApiResponse<Object>> handleMultipart(Exception e) {
        log.debug("업로드 요청 오류: {}", e.getMessage());
        return build(ErrorCode.INVALID_INPUT, null);
    }

    /**
     * 서비스가 입력 검증으로 던진 IllegalArgumentException → 400 + 그 메시지
     * (예: "지원하지 않는 이미지 확장자입니다." — 이전에는 500 "서버 오류"로 나가 관리자가 이유를 볼 수 없었다)
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Object>> handleIllegalArgument(IllegalArgumentException e) {
        log.debug("잘못된 입력: {}", e.getMessage());
        String message = e.getMessage() != null && !e.getMessage().isBlank()
                ? e.getMessage() : messageResolver.resolve(ErrorCode.INVALID_INPUT);
        return ResponseEntity.status(ErrorCode.INVALID_INPUT.getStatus())
                .body(ApiResponse.error(ErrorCode.INVALID_INPUT.name(), message, null));
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return build(ErrorCode.METHOD_NOT_ALLOWED, null);
    }

/** 업로드 파일이 spring.servlet.multipart.max-file-size(10MB) 를 넘음 → 413 (이전에는 500 으로 나갔다) */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> handleFileTooLarge(MaxUploadSizeExceededException e) {
        log.debug("업로드 크기 초과: {}", e.getMessage());
        return build(ErrorCode.FILE_TOO_LARGE, null);
    }

    /** JSON 이어야 할 요청을 다른 형식(Content-Type)으로 보냄 → 415 (이전에는 500 으로 나갔다) */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleMediaType(HttpMediaTypeNotSupportedException e) {
        log.debug("지원하지 않는 Content-Type: {}", e.getContentType());
        return build(ErrorCode.UNSUPPORTED_MEDIA_TYPE, null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNotFound(NoResourceFoundException e) {
        return build(ErrorCode.NOT_FOUND, null);
    }

    /** @PreAuthorize 등 메서드 보안에서 거부된 경우 */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> handleAccessDenied(AccessDeniedException e) {
        return build(ErrorCode.ACCESS_DENIED, null);
    }

    /** UNIQUE 제약 위반 등 (동시에 같은 이메일로 가입하는 경우 등) */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("데이터 무결성 위반: {}", e.getMostSpecificCause().getMessage());
        return build(ErrorCode.DATA_CONFLICT, null);
    }

    /**
     * 동시 수정 충돌 → 409 CONCURRENT_UPDATE (이전에는 500 으로 나갔다)
     * - OptimisticLockingFailureException : @Version 충돌 (예: schedule_seat 를 두 요청이 동시에 수정)
     * - PessimisticLockingFailureException: 비관적 잠금(SELECT ... FOR UPDATE) 대기 시간 초과·교착 상태
     *                                       (CannotAcquireLockException 포함)
     * 좌석 선점 경쟁처럼 사용자 잘못이 아닌 경쟁 상황이므로 "새로고침 후 다시 시도"만 안내하고 원인은 로그로 남긴다.
     */
    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ApiResponse<Object>> handleConcurrentUpdate(RuntimeException e) {
        log.warn("동시 수정 충돌: {}", e.getMessage());
        return build(ErrorCode.CONCURRENT_UPDATE, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleUnexpected(Exception e) {
        log.error("처리되지 않은 예외", e);
        return build(ErrorCode.INTERNAL_ERROR, null);
    }

    /** 목록 요소 검증이면 "파라미터명[번호]" 형태 */
    private String fieldName(ParameterValidationResult result) {
        String name = result.getMethodParameter().getParameterName();
        return result.getContainerIndex() != null ? name + "[" + result.getContainerIndex() + "]" : name;
    }

    private ResponseEntity<ApiResponse<Object>> build(ErrorCode errorCode, Object data, Object... args) {
        String message = messageResolver.resolve(errorCode, args);
        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.error(errorCode.name(), message, data));
    }
}
