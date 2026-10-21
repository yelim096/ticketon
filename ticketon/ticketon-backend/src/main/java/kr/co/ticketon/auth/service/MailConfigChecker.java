
package kr.co.ticketon.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MailConfigChecker {

    public MailConfigChecker(
            @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password) {

        System.out.println("메일 계정 설정 여부: "
                + !username.isBlank());

        System.out.println("메일 비밀번호 설정 여부: "
                + !password.isBlank());

        System.out.println("메일 비밀번호 길이: "
                + password.length());
    }
}
