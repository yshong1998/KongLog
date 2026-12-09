package my.konglog.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 초안 API 요청의 토큰을 확인한다.
 *
 * <p>요청 헤더 {@code Authorization: Bearer <토큰>}의 토큰이 서버 설정값의 토큰과 같으면, 이 요청에만 초안 API를
 * 부를 권한을 준다. 세션에는 아무것도 남기지 않는다. 토큰이 없거나 틀리면 아무것도 하지 않고 넘긴다. 그 뒤의
 * 권한 검사가 401로 막는다.
 *
 * <p>{@link DraftApiSecurityConfig}가 초안 API 주소에만 건다. 스프링 빈으로 등록하지 않는다. 등록하면 모든
 * 주소의 요청에 걸린다.
 */
class DraftTokenFilter extends OncePerRequestFilter {

    /** 토큰이 맞는 요청에 주는 권한의 이름. 관리자 권한(ADMIN)과 다른 이름이라 관리자 주소는 부를 수 없다. */
    static final String ROLE = "DRAFT_API";

    /** 토큰이 맞는 요청의 이름. 사람의 계정이 아니라서 이메일 대신 이 이름을 쓴다. */
    private static final String PRINCIPAL = "draft-api";

    /** 헤더 값에서 토큰 앞에 붙는 글자. "Bearer"는 대소문자를 구분하지 않는다. */
    private static final String SCHEME = "Bearer ";

    /** 설정값의 토큰을 SHA-256으로 바꾼 값. 쓸 수 있는 토큰이 없으면 null이다. */
    private final byte[] expectedDigest;

    DraftTokenFilter(DraftApiProperties properties) {
        this.expectedDigest = properties.usable() ? digest(properties.token()) : null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = bearerToken(request);
        if (token != null && matches(token)) {
            Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                    PRINCIPAL, null, List.of(new SimpleGrantedAuthority("ROLE_" + ROLE)));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }

    /** Authorization 헤더에서 토큰을 꺼낸다. 헤더가 없거나 Bearer 형식이 아니면 null이다. */
    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, SCHEME, 0, SCHEME.length())) {
            return null;
        }
        return header.substring(SCHEME.length()).strip();
    }

    /**
     * 받은 토큰이 설정값의 토큰과 같은지.
     *
     * <p>두 값을 SHA-256으로 바꾼 뒤에 비교한다. 바꾼 값은 길이가 항상 같고, 비교는 어디가 다르든 끝까지 한다.
     * 글자를 앞에서부터 비교하다 다른 곳에서 멈추면, 응답에 걸린 시간으로 앞의 몇 글자가 맞았는지 짐작할 수 있다.
     */
    private boolean matches(String token) {
        return expectedDigest != null && MessageDigest.isEqual(expectedDigest, digest(token));
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256은 모든 자바에 들어 있다.
            throw new IllegalStateException(e);
        }
    }
}
