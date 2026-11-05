
package kr.co.ticketon.global.config;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

import kr.co.ticketon.member.service.MemberService;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    // 프런트 허용 주소
    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    // 이미지 업로드 기본 경로
    @Value("${custom.upload-path}")
    private String uploadPath;

    // CORS 설정
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins.toArray(String[]::new))
                .allowCredentials(true)
                .allowedHeaders("*")
                .allowedMethods("*");
    }

    // 업로드된 이벤트 이미지 정적 리소스 설정
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {

        // 실제 경로: C:/ticketon-storage/imgs/events/
        Path eventImagePath = Path.of(uploadPath, "events");

        registry.addResourceHandler("/uploads/events/**")
                .addResourceLocations(eventImagePath.toUri().toString());

        // 실제 경로: C:/ticketon-storage/imgs/performances/
        // poster, intro 하위 폴더를 모두 이 경로에서 제공
        Path performanceImagePath = Path.of(uploadPath, "performances");
        registry.addResourceHandler("/uploads/performances/**")
                .addResourceLocations(performanceImagePath.toUri().toString());
    }



    // 최초 관리자 생성
    @Bean
    CommandLineRunner firstManager(
            MemberService members,
            @Value("${app.admin.id:}") String id,
            @Value("${app.admin.password:}") String password
    ) {
        return args -> members.superManagerCreate(id, password);
    }

    // 한국어 기본 설정
    @Bean
    public LocaleResolver localeResolver() {
        return new FixedLocaleResolver(Locale.KOREAN);
    }
}
