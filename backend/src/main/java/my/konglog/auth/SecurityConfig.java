package my.konglog.auth;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

/**
 * 로그인과 권한 설정.
 *
 * <ul>
 *   <li>로그인은 세션 쿠키 방식이다. 세션은 DB에 저장된다(Spring Session JDBC).
 *   <li>{@code /api/admin/}으로 시작하는 주소는 관리자만 부를 수 있다.
 *   <li>독자용 API는 로그인 없이 열려 있다.
 *   <li>내용을 바꾸는 요청(POST, PUT, DELETE 등)에는 CSRF 토큰이 있어야 한다. CSRF 검사는 다른 사이트가
 *       로그인한 사람의 브라우저를 이용해 몰래 보내는 요청을 막는 검사다.
 * </ul>
 */
@Configuration
public class SecurityConfig {

    static final String ADMIN_ROLE = "ADMIN";

    static final String LOGOUT_URL = "/api/auth/logout";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, CsrfTokenRepository csrfTokenRepository)
            throws Exception {
        http.authorizeHttpRequests(authorize -> authorize
                        // 로그인하지 않았으면 401, 로그인했지만 관리자가 아니면 403이다.
                        .requestMatchers("/api/admin/**")
                        .hasRole(ADMIN_ROLE)
                        .requestMatchers("/api/auth/me")
                        .authenticated()
                        // 독자용 API, 로그인, CSRF 토큰 받기, 상태 확인(/actuator/health)은 누구나 부를 수 있다.
                        .anyRequest()
                        .permitAll())
                // 허용할 주소는 CorsConfig가 정한다.
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
                // 로그인은 AuthController가 JSON으로 받는다. Spring이 기본으로 만드는 로그인 화면과 방식은 쓰지 않는다.
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                // 로그아웃하면 세션을 DB에서 바로 지운다. 같은 쿠키로는 다시 들어올 수 없다.
                .logout(logout -> logout.logoutUrl(LOGOUT_URL)
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // 기본 동작은 "로그인 화면으로 보내기"와 "로그인 뒤 돌아갈 주소를 세션에 기억하기"다.
                // 화면은 프론트엔드가 맡으므로 401만 내려주고, 돌아갈 주소도 기억하지 않는다.
                // 기억하게 두면 로그인하지 않은 요청마다 세션이 하나씩 생긴다.
                .exceptionHandling(handling -> handling.authenticationEntryPoint((request, response, exception) ->
                        response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .requestCache(AbstractHttpConfigurer::disable);
        return http.build();
    }

    /**
     * CSRF 토큰을 두는 곳. 세션에 둔다.
     *
     * <p>프론트엔드는 {@code GET /api/auth/csrf}로 토큰을 받아 요청 헤더에 넣어 보낸다.
     */
    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    /**
     * 비밀번호를 복원할 수 없는 값(해시)으로 바꾸고, 입력한 비밀번호가 그 값과 맞는지 확인한다.
     *
     * <p>저장된 값은 {@code {bcrypt}$2a$10$...}처럼 방법의 이름으로 시작한다. 이름이 빠진 값은 bcrypt로 보고 확인한다.
     * 계정을 DB에 직접 넣기 때문에 이름을 빠뜨릴 수 있는데, 그때 오류 대신 평소처럼 로그인되게 하기 위해서다.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        DelegatingPasswordEncoder encoder =
                (DelegatingPasswordEncoder) PasswordEncoderFactories.createDelegatingPasswordEncoder();
        encoder.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());
        return encoder;
    }

    /**
     * 이메일과 비밀번호가 맞는지 확인한다.
     *
     * <p>없는 이메일과 틀린 비밀번호는 같은 오류로 알린다. 없는 이메일일 때도 비밀번호 확인과 같은 계산을 한 번
     * 해서, 응답에 걸리는 시간으로 이메일이 있는지 알아내기 어렵게 한다.
     */
    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
