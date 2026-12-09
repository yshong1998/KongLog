package my.konglog.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 토큰을 확인하는 필터만 따로 확인한다. 서버를 띄우지 않는다.
 *
 * <p>설정값의 모양(없음, 짧음, 앞뒤 공백)에 따라 달라지는 동작을 본다. 주소별 응답 코드는 DraftApiTest가 확인한다.
 */
class DraftTokenFilterTest {

    /** 32자. 쓸 수 있는 가장 짧은 토큰이다. */
    private static final String TOKEN = "0123456789abcdef0123456789abcdef";

    @AfterEach
    void clearSecurityContext() {
        // 필터는 요청이 끝난 뒤 비우는 일을 하지 않는다. 실제로는 Spring Security가 비운다.
        SecurityContextHolder.clearContext();
    }

    @Test
    void 토큰이_맞으면_초안_API_권한만_준다() throws Exception {
        Authentication authentication = filter(TOKEN, "Bearer " + TOKEN);

        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_DRAFT_API");
    }

    @Test
    void 토큰이_틀리면_권한을_주지_않는다() throws Exception {
        assertThat(filter(TOKEN, "Bearer " + TOKEN + "x")).isNull();
        assertThat(filter(TOKEN, "Bearer " + TOKEN.substring(1))).isNull();
        // 대소문자가 다르면 다른 토큰이다
        assertThat(filter(TOKEN, "Bearer " + TOKEN.toUpperCase())).isNull();
    }

    @Test
    void 헤더가_없으면_권한을_주지_않는다() throws Exception {
        assertThat(filter(TOKEN, null)).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void 설정값이_비어_있으면_비어_있는_토큰을_보내도_권한을_주지_않는다(String configured) throws Exception {
        assertThat(filter(configured, "Bearer ")).isNull();
        assertThat(filter(configured, "Bearer")).isNull();
        assertThat(filter(configured, null)).isNull();
    }

    @Test
    void 설정값이_32자보다_짧으면_같은_값을_보내도_권한을_주지_않는다() throws Exception {
        String tooShort = TOKEN.substring(1);

        assertThat(filter(tooShort, "Bearer " + tooShort)).isNull();
    }

    @Test
    void 설정값의_앞뒤_공백은_지우고_비교한다() throws Exception {
        // 환경 변수에 줄바꿈이 딸려 들어온 경우
        assertThat(filter(TOKEN + "\n", "Bearer " + TOKEN)).isNotNull();
        assertThat(filter("  " + TOKEN + "  ", "Bearer " + TOKEN)).isNotNull();
    }

    @Test
    void Bearer는_대소문자를_구분하지_않는다() throws Exception {
        assertThat(filter(TOKEN, "bearer " + TOKEN)).isNotNull();
        assertThat(filter(TOKEN, "BEARER " + TOKEN)).isNotNull();
    }

    @Test
    void Bearer_형식이_아니면_권한을_주지_않는다() throws Exception {
        assertThat(filter(TOKEN, TOKEN)).isNull();
        assertThat(filter(TOKEN, "Basic " + TOKEN)).isNull();
        assertThat(filter(TOKEN, "Bearer" + TOKEN)).isNull();
    }

    /**
     * 필터에 요청 하나를 넣고, 필터가 준 권한을 돌려준다. 권한을 주지 않았으면 null이다.
     *
     * @param configured 서버 설정값의 토큰
     * @param authorization 요청의 Authorization 헤더 값. null이면 헤더를 넣지 않는다
     */
    private static Authentication filter(String configured, String authorization) throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/drafts");
        if (authorization != null) {
            request.addHeader(HttpHeaders.AUTHORIZATION, authorization);
        }

        new DraftTokenFilter(new DraftApiProperties(configured))
                .doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        return SecurityContextHolder.getContext().getAuthentication();
    }
}
