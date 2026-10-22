package kr.co.ticketon.global.config;

import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import kr.co.ticketon.member.service.MemberService;

/**
 * 웹 설정 (수업 예제 oneboot·exceptprj·myapp 의 WebConfig 와 같은 구성)
 * 1. addCorsMappings : 교차 출처(CORS) 설정. SecurityConfig 의 cors(withDefaults()) 가 이 설정을 사용한다.
 * 2. firstManager    : 서버 시작 시 최초 관리자 계정 생성 (CommandLineRunner)
 * 3. localeResolver  : Accept-Language(ko, en)에 따라 messages.properties / messages_en.properties 선택
 */
@Configuration // Spring 의 설정 파일임을 나타냄
public class WebConfig implements WebMvcConfigurer {

    // 교차 출처를 허용하는 프런트 주소 (app.cors.allowed-origins, 쉼표로 여러 개)
    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    /*
     * 1. allowedOrigins: 교차 출처를 허용하는 도메인
     * 2. allowCredentials(true): 쿠키(인증 정보)를 포함한 교차 출처 요청 허용.
     *    true 이면 allowedOrigins 에 와일드카드(*)를 쓸 수 없고 주소를 명시해야 한다.
     *    프런트(axios)에서도 withCredentials: true 를 설정해야 한다.
     * 3. allowedHeaders("*"): Content-Type, X-XSRF-TOKEN, X-Captcha-Id 등 모든 요청 헤더 허용
     * 개발 중에는 Vite proxy 로 같은 주소처럼 쓰므로 CORS 가 필요 없지만, 프런트를 다른 주소로 띄울 때를 위해 둔다.
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins.toArray(String[]::new))
                .allowCredentials(true) // 중요!
                .allowedHeaders("*")
                .allowedMethods("*");
    }

    /* 최초 관리자 생성: app.admin.id / app.admin.password (ADMIN_ID, ADMIN_PASSWORD 환경변수) */
    @Bean
    CommandLineRunner firstManager(
            MemberService members,
            @Value("${spring.mail.username:}") String email,
            @Value("${spring.mail.password:}") String password

            @Value("${app.admin.id:}") String id,
            @Value("${app.admin.password:}") String password


    ) {
        return args -> members.superManagerCreate(id, password);
    }

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setDefaultLocale(Locale.KOREAN);
        resolver.setSupportedLocales(List.of(Locale.KOREAN, Locale.ENGLISH));
        return resolver;
    }
}
