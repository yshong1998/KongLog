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
 * <p>지금은 읽기(GET)만 허용하고 쿠키는 받지 않는다.
 *
 * <p>이 설정은 Spring Security가 읽어서 로그인 확인보다 먼저 적용한다. 브라우저가 본 요청 전에 보내는 사전
 * 요청(OPTIONS)에는 쿠키가 없어서, 로그인 확인이 먼저면 사전 요청이 막힌다.
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
public class CorsConfig {

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (corsProperties.allowedOrigins().isEmpty()) {
            return source;
        }
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET"));
        configuration.setAllowCredentials(false);
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
