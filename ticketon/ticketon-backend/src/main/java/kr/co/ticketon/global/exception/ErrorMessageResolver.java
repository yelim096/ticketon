package kr.co.ticketon.global.exception;

import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * ErrorCode → 현재 요청 언어(Accept-Language)의 메시지.
 */
@Component
@RequiredArgsConstructor
public class ErrorMessageResolver {

    private final MessageSource messageSource;

    /** 컨트롤러 단계: DispatcherServlet 이 LocaleResolver 로 정한 언어 사용 */
    public String resolve(ErrorCode errorCode, Object... args) {
        return resolve(LocaleContextHolder.getLocale(), errorCode, args);
    }

    public String resolve(Locale locale, ErrorCode errorCode, Object... args) {
        return messageSource.getMessage(errorCode.messageKey(), args, errorCode.name(), locale);
    }
}
