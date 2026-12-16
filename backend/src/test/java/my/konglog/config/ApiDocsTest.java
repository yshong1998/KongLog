package my.konglog.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * API 문서를 확인한다. 설정을 따로 넣지 않은 기본 상태이고, 배포 환경이 이 상태다.
 *
 * <p>문서(JSON)는 로그인 없이 열려 있고 초안 API만 담는다. 문서를 브라우저로 보는 화면은 꺼져 있다.
 */
@SpringBootTest
class ApiDocsTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void 문서는_로그인과_토큰_없이_볼_수_있다() throws Exception {
        mockMvc.perform(get("/api/docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("KongLog 초안 API"));
    }

    @Test
    void 문서에는_초안_API의_주소만_나온다() throws Exception {
        Map<String, Object> paths = JsonPath.read(docs(), "$.paths");

        // 관리자 API(/api/admin), 로그인 API(/api/auth), 독자용 API(/api/posts, /api/tags)는 없다
        assertThat(paths).containsOnlyKeys("/api/drafts", "/api/drafts/{id}", "/api/drafts/images");
    }

    @Test
    void 문서에는_만들기_목록_조회_고치기만_있고_게시와_삭제는_없다() throws Exception {
        String docs = docs();

        Map<String, Object> collection = JsonPath.read(docs, "$.paths['/api/drafts']");
        Map<String, Object> one = JsonPath.read(docs, "$.paths['/api/drafts/{id}']");
        assertThat(collection).containsOnlyKeys("get", "post");
        assertThat(one).containsOnlyKeys("get", "put");
    }

    @Test
    void 문서에_이미지_올리는_방법이_나온다() throws Exception {
        String docs = docs();

        Map<String, Object> images = JsonPath.read(docs, "$.paths['/api/drafts/images']");
        assertThat(images).containsOnlyKeys("post");
        Map<String, Object> upload = JsonPath.read(docs, "$.paths['/api/drafts/images'].post.responses");
        assertThat(upload).containsOnlyKeys("201", "400", "401", "413", "502", "503");
        // 파일은 JSON이 아니라 multipart/form-data로 보낸다
        Map<String, Object> content =
                JsonPath.read(docs, "$.paths['/api/drafts/images'].post.requestBody.content");
        assertThat(content).containsOnlyKeys("multipart/form-data");
        Map<String, Object> file = JsonPath.read(content, "$['multipart/form-data'].schema.properties.file");
        assertThat(file).containsEntry("type", "string").containsEntry("format", "binary");
        assertThat(JsonPath.<List<String>>read(content, "$['multipart/form-data'].schema.required"))
                .containsExactly("file");
    }

    @Test
    void 문서에_인증_방법이_나온다() throws Exception {
        mockMvc.perform(get("/api/docs"))
                .andExpect(jsonPath("$.components.securitySchemes.draftToken.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.draftToken.scheme").value("bearer"))
                // 모든 주소에 이 인증이 필요하다고 적혀 있다
                .andExpect(jsonPath("$.security[0].draftToken").exists());
    }

    @Test
    void 문서에_요청과_응답의_예시가_나온다() throws Exception {
        mockMvc.perform(get("/api/docs"))
                .andExpect(jsonPath("$.components.schemas.DraftRequest.properties.title.example")
                        .value("JPA N+1 문제를 만났을 때"))
                .andExpect(jsonPath("$.components.schemas.DraftRequest.properties.slug.example")
                        .value("jpa-n-plus-one"))
                .andExpect(jsonPath("$.components.schemas.DraftRequest.properties.tags.example[0]")
                        .value("JPA"))
                .andExpect(jsonPath("$.components.schemas.DraftResponse.properties.id.example")
                        .value(42))
                // 꼭 있어야 하는 칸은 제목뿐이다
                .andExpect(jsonPath("$.components.schemas.DraftRequest.required[*]").value("title"))
                // 요청과 응답이 JSON이라고 적혀 있다
                .andExpect(jsonPath("$.paths['/api/drafts'].post.requestBody.content['application/json']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/drafts'].post.responses['201'].content['application/json']")
                        .exists())
                // 오류 응답의 모양도 나온다
                .andExpect(jsonPath("$.components.schemas.PostErrorResponse.properties.code")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/drafts'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/drafts/{id}'].put.responses['404']")
                        .exists());
    }

    @Test
    void 문서의_서버_주소는_문서를_받은_곳을_기준으로_한다() throws Exception {
        // 서버가 프록시 뒤에서 알고 있는 자기 주소(http://localhost:8080 등)가 문서에 들어가지 않는다
        mockMvc.perform(get("/api/docs")).andExpect(jsonPath("$.servers[*].url").value("/"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/docs/ui", "/api/docs/swagger-ui/index.html", "/swagger-ui/index.html", "/swagger-ui.html"})
    void 문서를_보는_화면은_기본으로_꺼져_있다(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs.yaml"})
    void 문서는_정해_둔_주소에만_있다(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isNotFound());
    }

    private String docs() throws Exception {
        return mockMvc.perform(get("/api/docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
