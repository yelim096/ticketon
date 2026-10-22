package kr.co.ticketon.auth.service;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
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
    @Value("${spring.mail.username}")
    private String username;

    /** Gmail 앱 비밀번호 (MAIL_PASSWORD 환경변수) — 로그에는 길이만 출력한다 */
    @Value("${spring.mail.password}")
    private String password;

    @Value("${spring.mail.username}")
    private String from;

//    private String subject;

    @Value("${app.verification.code-validity}")
    private Duration codeValidity;

    /**
     * 서버 시작 시 메일 설정 점검 (비밀번호 원문은 출력하지 않음).
     * 앱 비밀번호는 영문 소문자 16자리, 공백 없음이어야 한다.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void checkSettings() {
        String pw = password == null ? "" : password;
        log.info("[메일 설정] username={}, from={}, password 길이={} (16이어야 함), 공백 포함={}, 따옴표 포함={}",
                username, from, pw.length(), pw.chars().anyMatch(Character::isWhitespace),
                pw.contains("\"") || pw.contains("'"));
    }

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
        System.out.println("이메일 from : " +from);
        System.out.println("이메일 target : " +target);
        System.out.println("이메일 username : " +username);
        System.out.println("이메일 password : " +password);


        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(target);
        message.setSubject("[TicketOn] 인증번호 안내");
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
//            throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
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
