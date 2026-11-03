package kr.co.ticketon.global.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** 예전에 500 으로 나가던 요청 오류가 알맞은 상태 코드로 나가는지 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(mock(ErrorMessageResolver.class));

    @Test
    void tooLargeUploadIs413() {
        var response = handler.handleFileTooLarge(new MaxUploadSizeExceededException(10L * 1024 * 1024));
        assertEquals(413, response.getStatusCode().value());
        assertEquals("FILE_TOO_LARGE", response.getBody().getCode());
    }

    @Test
    void wrongContentTypeIs415() {
        var response = handler.handleMediaType(
                new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON)));
        assertEquals(415, response.getStatusCode().value());
        assertEquals("UNSUPPORTED_MEDIA_TYPE", response.getBody().getCode());
    }
}
