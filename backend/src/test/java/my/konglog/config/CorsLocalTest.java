package my.konglog.config;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** ./gradlew bootRun 으로 띄웠을 때처럼 로컬 프론트 주소를 허용하고 CORS를 확인한다. 그 값은 build.gradle이 넣는다. */
@SpringBootTest(properties = "konglog.cors.allowed-origins=" + CorsLocalTest.FRONT)
class CorsLocalTest {

    static final String FRONT = "http://localhost:3000";

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // CORS는 Spring Security가 적용한다. 실제 서버처럼 Spring Security를 거치게 한다.
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void 로컬_프론트_주소의_요청에는_허용_헤더가_붙는다() throws Exception {
        mockMvc.perform(get("/api/tags").header(HttpHeaders.ORIGIN, FRONT))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT));
    }

    @Test
    void 다른_주소의_요청에는_허용_헤더가_붙지_않는다() throws Exception {
        mockMvc.perform(get("/api/tags").header(HttpHeaders.ORIGIN, "http://example.com"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void 쿠키를_함께_보내는_요청을_허용한다() throws Exception {
        mockMvc.perform(get("/api/tags").header(HttpHeaders.ORIGIN, FRONT))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT", "DELETE"})
    void 읽기와_내용을_바꾸는_방식의_사전_요청을_허용한다(String method) throws Exception {
        // 브라우저는 GET이 아니거나 헤더를 더 붙인 요청을 보내기 전에 OPTIONS로 먼저 물어본다(사전 요청).
        // 사전 요청에는 쿠키도 CSRF 토큰도 없다. 그래도 로그인 확인과 CSRF 검사에 막히지 않아야 한다.
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT));
    }

    @Test
    void 관리자_주소의_사전_요청도_로그인_없이_허용한다() throws Exception {
        mockMvc.perform(options("/api/admin/posts")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT));
    }

    @Test
    void 허용하지_않는_방식의_사전_요청은_거부한다() throws Exception {
        mockMvc.perform(options("/api/tags")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void 본문_형식과_CSRF_토큰_헤더를_보낼_수_있다() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type, x-csrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "content-type, x-csrf-token"));
    }

    @Test
    void 다른_주소의_사전_요청은_거부한다() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
