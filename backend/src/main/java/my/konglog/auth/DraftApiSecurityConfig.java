package my.konglog.auth;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/**
 * 초안 API({@code /api/drafts})의 권한 설정. 세션 로그인({@link SecurityConfig})과 따로 둔다.
 *
 * <ul>
 *   <li>요청 헤더의 토큰만 본다. 세션 쿠키는 읽지 않는다. 관리자로 로그인한 브라우저의 쿠키로도 부를 수 없다.
 *   <li>토큰이 없거나 틀리면 401이다. 서버 설정값에 토큰이 없으면 모든 요청이 401이다.
 *   <li>세션을 만들지 않는다. 요청마다 토큰을 다시 확인한다.
 *   <li>CSRF 검사를 하지 않는다. CSRF는 브라우저가 쿠키를 저절로 붙여 보내는 것을 이용하는 공격인데, 여기서는
 *       쿠키를 보지 않는다.
 *   <li>CORS 허락도 하지 않는다. 다른 주소의 화면이 브라우저에서 부르는 API가 아니다.
 * </ul>
 *
 * <p>이 토큰으로 관리자 주소({@code /api/admin/})는 부를 수 없다. 토큰을 확인하는 필터가 이 설정에만 있어서,
 * 다른 주소에서는 토큰이 든 헤더를 읽지 않는다.
 */
@Configuration
@EnableConfigurationProperties(DraftApiProperties.class)
public class DraftApiSecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(DraftApiSecurityConfig.class);

    /** 번호가 작을수록 먼저 본다. 초안 API 주소는 이 설정이 먼저 맡고, 나머지 주소는 SecurityConfig가 맡는다. */
    @Bean
    @Order(1)
    SecurityFilterChain draftApiSecurityFilterChain(HttpSecurity http, DraftApiProperties properties)
            throws Exception {
        if (!properties.hasToken()) {
            log.info("초안 API 토큰(DRAFT_API_TOKEN)이 없다. 초안 API의 모든 요청을 401로 거부한다.");
        } else if (!properties.usable()) {
            log.warn(
                    "초안 API 토큰(DRAFT_API_TOKEN)이 {}자보다 짧아서 쓰지 않는다. 초안 API의 모든 요청을 401로 거부한다.",
                    DraftApiProperties.MIN_TOKEN_LENGTH);
        }

        http.securityMatcher("/api/drafts", "/api/drafts/**")
                .authorizeHttpRequests(
                        authorize -> authorize.anyRequest().hasRole(DraftTokenFilter.ROLE))
                .addFilterBefore(new DraftTokenFilter(properties), AuthorizationFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                // 토큰이 없거나 틀리면 401이다. 어떤 방법으로 인증하는지를 응답 헤더로 알려 준다.
                .exceptionHandling(handling -> handling.authenticationEntryPoint((request, response, exception) -> {
                    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                }));
        return http.build();
    }
}
