package my.konglog.post;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 서버 설정값에 초안 API 토큰이 없을 때를 확인한다. 설정을 따로 넣지 않은 기본 상태다.
 *
 * <p>그때는 초안 API의 모든 요청을 거부한다. 토큰을 넣지 않고 배포해도 초안 API가 열려 있지 않아야 한다.
 */
@SpringBootTest
@Transactional
class DraftApiWithoutTokenSettingTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @ParameterizedTest
    @CsvSource({"GET, /api/drafts", "POST, /api/drafts", "GET, /api/drafts/1", "PUT, /api/drafts/1"})
    void 토큰_설정이_없으면_토큰을_넣지_않은_요청은_401이다(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // 비어 있는 설정값과 비어 있는 토큰이 "같다"고 통과하면 안 된다
                "Bearer ",
                "Bearer",
                "Bearer null",
                "Bearer undefined",
                // 다른 테스트가 쓰는 토큰
                "Bearer " + DraftApiTest.TOKEN
            })
    void 토큰_설정이_없으면_어떤_토큰을_넣어도_401이다(String authorization) throws Exception {
        mockMvc.perform(get("/api/drafts").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/drafts")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 토큰_설정이_없을_때_거부된_요청으로는_글이_만들어지지_않는다() throws Exception {
        mockMvc.perform(post("/api/drafts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/posts")
                        .with(user("admin@draft-test.example").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posts", hasSize(0)));
    }
}
