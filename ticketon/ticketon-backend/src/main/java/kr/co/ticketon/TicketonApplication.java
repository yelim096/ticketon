package kr.co.ticketon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling; // 💡 임포트 필수

@EnableScheduling       // 스케줄러 활성화
@EnableJpaAuditing      // JPA Auditing (생성일자 자동 주입) 활성화 <- 이 부분이 핵심입니다!
@SpringBootApplication
public class TicketonApplication {
    public static void main(String[] args) {
        SpringApplication.run(TicketonApplication.class, args);
    }
}