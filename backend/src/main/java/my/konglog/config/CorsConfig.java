package my.konglog.config;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * /api 주소의 CORS 설정. 로컬 개발용이다.
 *
 * <p>배포 환경에서는 프론트와 백엔드가 같은 도메인이라 CORS가 필요 없다. 그래서 허용할 주소를 따로 넣지 않으면
 * 어떤 주소도 허용하지 않는다.
 *
 * <p>허용한 주소에는 쿠키를 함께 보내는 요청과, 읽기 말고 내용을 바꾸는 요청도 받는다. 로컬에서 프론트 개발
 * 서버(다른 포트)가 로그인과 관리자 API를 부를 수 있어야 하기 때문이다.
 *
 * <p>이 설정은 Spring Security가 읽어서 로그인 확인보다 먼저 적용한다. 브라우저가 본 요청 전에 보내는 사전
 * 요청(OPTIONS)에는 쿠키가 없어서, 로그인 확인이 먼저면 사전 요청이 막힌다.
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
public class CorsConfig {

    /** 브라우저가 보낼 수 있는 요청 헤더. X-CSRF-TOKEN은 CSRF 토큰을 넣는 헤더다. */
    static final List<String> ALLOWED_HEADERS = List.of("Content-Type", "X-CSRF-TOKEN");

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (corsProperties.allowedOrigins().isEmpty()) {
            return source;
        }
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        configuration.setAllowedHeaders(ALLOWED_HEADERS);
        configuration.setAllowCredentials(true);
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
