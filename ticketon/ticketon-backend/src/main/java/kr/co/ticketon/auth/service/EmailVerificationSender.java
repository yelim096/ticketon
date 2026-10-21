package kr.co.ticketon.auth.service;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Java Mail + Google SMTP 로 인증번호 메일 발송.
 * Gmail 은 계정 비밀번호가 아니라 "앱 비밀번호"(2단계 인증 필요)를 MAIL_PASSWORD 에 넣는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailVerificationSender {

    private final JavaMailSender mailSender;

    /** Gmail 계정 (MAIL_USERNAME 환경변수) */
    @Value("${spring.mail.username:}")
    private String username;

    @Value("${app.verification.mail.from}")
    private String from;

    @Value("${app.verification.mail.subject}")
    private String subject;

    @Value("${app.verification.code-validity}")
    private Duration codeValidity;

    /**
     * @param target 정규화된 이메일
     * @param code   6자리 인증번호 원문
     * @throws BusinessException VERIFICATION_SEND_FAILED
     */
    public void send(String target, String code) {
        if (username == null || username.isBlank()) {
            log.error("[메일 발송 실패] MAIL_USERNAME 이 비어 있습니다. 실행 설정의 환경변수(MAIL_USERNAME, MAIL_PASSWORD)가 적용됐는지 확인하세요.");
            throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(target);
        message.setSubject(subject);
        message.setText("""
                TicketOn 인증번호 안내입니다.

                인증번호: %s

                %d분 안에 입력해 주세요.
                본인이 요청하지 않았다면 이 메일을 무시하셔도 됩니다.
                """.formatted(code, codeValidity.toMinutes()));

        try {
            mailSender.send(message);
        } catch (MailAuthenticationException e) {
            log.error("[메일 발송 실패] Gmail 로그인 실패(535). MAIL_PASSWORD 에 계정 비밀번호가 아니라 "
                    + "앱 비밀번호 16자리(공백 없이)를 넣었는지, 2단계 인증이 켜져 있는지 확인하세요. username={}", username, e);
            throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
        } catch (MailSendException e) {
            log.error("[메일 발송 실패] SMTP 연결·발송 오류. 방화벽/백신이 smtp.gmail.com:587 을 막는지, "
                    + "MAIL_FROM 이 Gmail 계정과 같은지 확인하세요. target={}", target, e);
            throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
        } catch (MailException e) {
            log.error("[메일 발송 실패] target={}", target, e);
            throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
        }
    }
}
