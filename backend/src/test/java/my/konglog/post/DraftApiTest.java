package my.konglog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/**
 * 초안 API(/api/drafts)를 실제 DB에 대고 확인한다. 서버 설정값에 토큰이 있을 때다.
 *
 * <p>권한 검사를 거치게 해서 부른다. 따로 적지 않은 요청은 맞는 토큰을 헤더에 넣은 요청이다. 쿠키도 CSRF 토큰도
 * 넣지 않는다. 게시처럼 초안 API로 할 수 없는 일은 관리자 글 API로 한다.
 *
 * <p>테스트마다 트랜잭션을 되돌리므로 DB에 데이터가 남지 않는다. 요청을 보내기 전마다 메모리의 엔티티를 비워서,
 * 요청이 앞 요청의 결과를 DB에서 다시 읽게 한다.
 */
@SpringBootTest(properties = "konglog.draft-api.token=" + DraftApiTest.TOKEN)
@Transactional
class DraftApiTest {

    /** 테스트에만 쓰는 토큰이라 저장소에 있어도 된다. 32자 이상이어야 서버가 쓴다. */
    static final String TOKEN = "draft-api-test-token-0123456789-abcdefghij";

    @Autowired
    WebApplicationContext context;

    @Autowired
    EntityManager entityManager;

    @Autowired
    JsonMapper jsonMapper;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ---------- 토큰 ----------

    @ParameterizedTest
    @CsvSource({"GET, /api/drafts", "POST, /api/drafts", "GET, /api/drafts/1", "PUT, /api/drafts/1"})
    void 토큰이_없으면_401이다(String method, String path) throws Exception {
        withoutToken(request(HttpMethod.valueOf(method), path).content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized())
                // 어떤 방법으로 인증하는지 알려 준다
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @ParameterizedTest
    @CsvSource({"GET, /api/drafts", "POST, /api/drafts", "GET, /api/drafts/1", "PUT, /api/drafts/1"})
    void 토큰이_틀리면_401이다(String method, String path) throws Exception {
        withoutToken(request(HttpMethod.valueOf(method), path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN + "x")
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // Bearer 없이 토큰만
                TOKEN,
                // 다른 인증 방법의 이름
                "Basic " + TOKEN,
                "Token " + TOKEN,
                // 토큰이 비어 있음
                "Bearer ",
                "Bearer",
                // 토큰의 앞부분만
                "Bearer draft-api-test-token"
            })
    void 헤더의_모양이_맞지_않으면_401이다(String authorization) throws Exception {
        withoutToken(get("/api/drafts").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 토큰이_없는_요청으로는_글이_만들어지지_않는다() throws Exception {
        withoutToken(post("/api/drafts").content("{\"title\":\"제목\"}")).andExpect(status().isUnauthorized());

        asAdmin(get("/api/admin/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
    }

    @Test
    void Bearer는_대소문자를_구분하지_않는다() throws Exception {
        withoutToken(get("/api/drafts").header(HttpHeaders.AUTHORIZATION, "bearer " + TOKEN))
                .andExpect(status().isOk());
    }

    @Test
    void 관리자로_로그인한_세션만으로는_초안_API를_부를_수_없다() throws Exception {
        // 관리자로 로그인한 브라우저의 세션. 쿠키가 가리키는 것이 이 세션이다.
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "admin@draft-test.example", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

        // 이 세션으로 관리자 주소는 부를 수 있다
        mockMvc.perform(get("/api/admin/posts").session(session)).andExpect(status().isOk());
        // 초안 API는 세션을 보지 않는다
        mockMvc.perform(get("/api/drafts").session(session)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/drafts")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/admin/posts",
        "POST, /api/admin/posts",
        "GET, /api/admin/posts/{id}",
        "PUT, /api/admin/posts/{id}",
        "POST, /api/admin/posts/{id}/publish",
        "DELETE, /api/admin/posts/{id}",
        "GET, /api/admin/tags",
        "GET, /api/auth/me"
    })
    void 초안_토큰으로는_관리자_주소와_로그인이_필요한_주소를_부를_수_없다(String method, String path) throws Exception {
        long id = create(fields("제목", "slug", "요약", "본문"));

        // CSRF 토큰은 넣는다. 넣지 않으면 CSRF 검사에서 먼저 403으로 끝나, 토큰이 통하는지를 확인할 수 없다.
        withToken(request(HttpMethod.valueOf(method), path, id)
                        .with(csrf())
                        .content("{\"title\":\"바꾼 제목\",\"version\":0}"))
                .andExpect(status().isUnauthorized());

        // 글은 그대로 초안으로 남아 있다
        asAdmin(get("/api/admin/posts/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("제목"));
    }

    // ---------- 만들기 ----------

    @Test
    void 초안을_만들면_201이고_보낸_값이_내려온다() throws Exception {
        Map<String, Object> body = fields("JPA N+1 문제", "jpa-n-plus-one", "요약", "# 본문\n\n내용");
        body.put("tags", List.of("Spring", "JPA"));

        String response = contentOf(withToken(post("/api/drafts").content(json(body))).andExpect(status().isCreated()));

        Map<String, Object> draft = JsonPath.read(response, "$");
        assertThat(draft).containsOnlyKeys("id", "title", "slug", "summary", "content", "tags", "updatedAt");
        assertThat(draft)
                .containsEntry("title", "JPA N+1 문제")
                .containsEntry("slug", "jpa-n-plus-one")
                .containsEntry("summary", "요약")
                .containsEntry("content", "# 본문\n\n내용")
                // 태그는 이름순이다
                .containsEntry("tags", List.of("JPA", "Spring"));
        assertThat(draft.get("id")).isNotNull();
        assertThat(draft.get("updatedAt")).isNotNull();
    }

    @Test
    void 제목만_있어도_초안이_만들어진다() throws Exception {
        withToken(post("/api/drafts").content("{\"title\":\"제목만\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("제목만"))
                .andExpect(jsonPath("$.slug").value(nullValue()))
                .andExpect(jsonPath("$.summary").value(""))
                .andExpect(jsonPath("$.content").value(""))
                .andExpect(jsonPath("$.tags", hasSize(0)));
    }

    @Test
    void 만든_글은_초안이고_독자에게_보이지_않는다() throws Exception {
        long id = create(fields("제목", "draft-only", "요약", "본문"));

        asAdmin(get("/api/admin/posts/" + id)).andExpect(jsonPath("$.status").value("DRAFT"));
        asReader(get("/api/posts")).andExpect(jsonPath("$.posts[*].slug", not(hasItem("draft-only"))));
        asReader(get("/api/posts/draft-only")).andExpect(status().isNotFound());
    }

    @Test
    void 요청에_상태를_바꾸는_값을_넣어도_초안으로_만들어진다() throws Exception {
        Map<String, Object> body = fields("제목", "with-status", "요약", "본문");
        body.put("status", "PUBLISHED");
        body.put("published", true);
        body.put("publishedAt", "2026-01-01T00:00:00Z");

        long id = idOf(contentOf(withToken(post("/api/drafts").content(json(body))).andExpect(status().isCreated())));

        asAdmin(get("/api/admin/posts/" + id))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()));
        asReader(get("/api/posts/with-status")).andExpect(status().isNotFound());
    }

    @Test
    void 제목이_없으면_400이다() throws Exception {
        withToken(post("/api/drafts").content("{\"slug\":\"no-title\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.field").value("title"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Upper-Case", "한글", "double--hyphen", "-start", "end-", "has space"})
    void 슬러그가_규칙에_맞지_않으면_고쳐서_저장하지_않고_400이다(String slug) throws Exception {
        withToken(post("/api/drafts").content(json(fields("제목", slug, "요약", "본문"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.field").value("slug"));
    }

    @Test
    void 다른_글과_슬러그가_겹치면_409다() throws Exception {
        long published = create(fields("게시 글", "taken", "요약", "본문"));
        publish(published);

        withToken(post("/api/drafts").content(json(fields("새 글", "taken", "요약", "본문"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_DUPLICATED"));
    }

    // ---------- 목록 ----------

    @Test
    void 목록에는_초안만_나오고_마지막_수정_시각_최신순이다() throws Exception {
        long first = create(fields("첫 초안", "first", "요약", "본문"));
        long published = create(fields("게시 글", "published", "요약", "본문"));
        long second = create(fields("둘째 초안", "second", "요약", "본문"));
        publish(published);
        // 가장 먼저 만든 초안을 고친다. 방금 고친 초안이 맨 위로 온다.
        update(first, fields("첫 초안 고침", "first", "요약", "본문")).andExpect(status().isOk());

        withToken(get("/api/drafts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drafts[*].id", contains((int) first, (int) second)))
                .andExpect(jsonPath("$.drafts[0].title").value("첫 초안 고침"));
    }

    @Test
    void 목록의_초안에는_id_제목_슬러그_태그_마지막_수정_시각이_있고_요약과_본문은_없다() throws Exception {
        Map<String, Object> body = fields("제목", "listed", "요약", "본문");
        body.put("tags", List.of("Spring", "JPA"));
        long id = create(body);

        String response = contentOf(withToken(get("/api/drafts")).andExpect(status().isOk()));

        Map<String, Object> draft = JsonPath.read(response, "$.drafts[0]");
        assertThat(draft).containsOnlyKeys("id", "title", "slug", "tags", "updatedAt");
        assertThat(draft)
                .containsEntry("id", (int) id)
                .containsEntry("title", "제목")
                .containsEntry("slug", "listed")
                .containsEntry("tags", List.of("JPA", "Spring"));
        assertThat(draft.get("updatedAt")).isNotNull();
    }

    @Test
    void 관리자가_에디터로_만든_초안도_목록에_나온다() throws Exception {
        long id = idOf(contentOf(asAdmin(post("/api/admin/posts").content("{\"title\":\"에디터로 만든 초안\"}"))
                .andExpect(status().isCreated())));

        withToken(get("/api/drafts")).andExpect(jsonPath("$.drafts[*].id", contains((int) id)));
    }

    @Test
    void 초안이_없으면_목록이_비어_있다() throws Exception {
        long published = create(fields("게시 글", "published", "요약", "본문"));
        publish(published);

        withToken(get("/api/drafts")).andExpect(status().isOk()).andExpect(jsonPath("$.drafts", hasSize(0)));
    }

    // ---------- 한 편 ----------

    @Test
    void 초안_한_편을_읽는다() throws Exception {
        Map<String, Object> body = fields("제목", "one", "요약", "# 본문");
        body.put("tags", List.of("Spring"));
        long id = create(body);

        withToken(get("/api/drafts/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) id))
                .andExpect(jsonPath("$.title").value("제목"))
                .andExpect(jsonPath("$.slug").value("one"))
                .andExpect(jsonPath("$.summary").value("요약"))
                .andExpect(jsonPath("$.content").value("# 본문"))
                .andExpect(jsonPath("$.tags", contains("Spring")))
                .andExpect(jsonPath("$.updatedAt").value(notNullValue()));
    }

    @Test
    void 없는_글을_읽으면_404다() throws Exception {
        withToken(get("/api/drafts/999999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));
    }

    @Test
    void 게시된_글은_읽을_수_없고_404다() throws Exception {
        long id = create(fields("제목", "published", "요약", "본문"));
        publish(id);

        withToken(get("/api/drafts/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));
    }

    @Test
    void id가_숫자가_아니면_400이다() throws Exception {
        withToken(get("/api/drafts/abc")).andExpect(status().isBadRequest());
    }

    // ---------- 고치기 ----------

    @Test
    void 초안을_고치면_다섯_칸이_통째로_바뀐다() throws Exception {
        Map<String, Object> before = fields("제목", "before", "요약", "본문");
        before.put("tags", List.of("Spring", "JPA"));
        long id = create(before);

        Map<String, Object> after = fields("바꾼 제목", "after", "바꾼 요약", "바꾼 본문");
        after.put("tags", List.of("JPA", "Docker"));
        update(id, after)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) id))
                .andExpect(jsonPath("$.title").value("바꾼 제목"))
                .andExpect(jsonPath("$.slug").value("after"))
                .andExpect(jsonPath("$.summary").value("바꾼 요약"))
                .andExpect(jsonPath("$.content").value("바꾼 본문"))
                .andExpect(jsonPath("$.tags", contains("Docker", "JPA")));

        // 다시 읽어도 같다
        withToken(get("/api/drafts/" + id))
                .andExpect(jsonPath("$.title").value("바꾼 제목"))
                .andExpect(jsonPath("$.tags", contains("Docker", "JPA")));
    }

    @Test
    void 보내지_않은_칸은_비워진다() throws Exception {
        Map<String, Object> before = fields("제목", "before", "요약", "본문");
        before.put("tags", List.of("Spring"));
        long id = create(before);

        withToken(put("/api/drafts/" + id).content("{\"title\":\"제목만 남김\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("제목만 남김"))
                .andExpect(jsonPath("$.slug").value(nullValue()))
                .andExpect(jsonPath("$.summary").value(""))
                .andExpect(jsonPath("$.content").value(""))
                .andExpect(jsonPath("$.tags", hasSize(0)));
    }

    @Test
    void 고칠_때_제목이_없으면_400이고_글이_바뀌지_않는다() throws Exception {
        long id = create(fields("제목", "slug", "요약", "본문"));

        withToken(put("/api/drafts/" + id).content("{\"content\":\"본문만 보냄\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.field").value("title"));

        withToken(get("/api/drafts/" + id)).andExpect(jsonPath("$.content").value("본문"));
    }

    @Test
    void 초안을_고치면_글의_버전이_달라져서_에디터가_예전_버전으로_저장하면_409다() throws Exception {
        long id = create(fields("제목", "slug", "요약", "본문"));
        // 에디터가 글을 열었다
        long versionWhenOpened = versionOf(id);

        // 그 사이 초안 API가 같은 글을 고쳤다
        update(id, fields("제목", "slug", "요약", "AI가 고친 본문")).andExpect(status().isOk());

        assertThat(versionOf(id)).isNotEqualTo(versionWhenOpened);
        // 에디터가 열 때 받은 버전으로 저장한다
        Map<String, Object> fromEditor = fields("제목", "slug", "요약", "에디터가 고친 본문");
        fromEditor.put("version", versionWhenOpened);
        asAdmin(put("/api/admin/posts/" + id).content(json(fromEditor)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        // 초안 API가 저장한 내용이 남아 있다
        withToken(get("/api/drafts/" + id)).andExpect(jsonPath("$.content").value("AI가 고친 본문"));
    }

    @Test
    void 초안_API는_버전을_확인하지_않아서_에디터가_고친_뒤에도_저장된다() throws Exception {
        long id = create(fields("제목", "slug", "요약", "본문"));
        Map<String, Object> fromEditor = fields("제목", "slug", "요약", "에디터가 고친 본문");
        fromEditor.put("version", versionOf(id));
        asAdmin(put("/api/admin/posts/" + id).content(json(fromEditor))).andExpect(status().isOk());

        update(id, fields("제목", "slug", "요약", "AI가 고친 본문"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("AI가 고친 본문"));
    }

    @Test
    void 게시된_글은_고칠_수_없고_404이며_글이_바뀌지_않는다() throws Exception {
        long id = create(fields("제목", "published", "요약", "본문"));
        publish(id);
        long versionBefore = versionOf(id);

        update(id, fields("바꾼 제목", "changed", "바꾼 요약", "바꾼 본문"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        asAdmin(get("/api/admin/posts/" + id))
                .andExpect(jsonPath("$.title").value("제목"))
                .andExpect(jsonPath("$.slug").value("published"))
                .andExpect(jsonPath("$.content").value("본문"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.version").value((int) versionBefore));
        asReader(get("/api/posts/published")).andExpect(status().isOk());
    }

    @Test
    void 게시를_취소한_글은_다시_읽고_고칠_수_있다() throws Exception {
        long id = create(fields("제목", "back-to-draft", "요약", "본문"));
        publish(id);
        asAdmin(post("/api/admin/posts/" + id + "/unpublish")).andExpect(status().isOk());

        withToken(get("/api/drafts/" + id)).andExpect(status().isOk());
        update(id, fields("제목", "back-to-draft", "요약", "고친 본문"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("고친 본문"));
        withToken(get("/api/drafts")).andExpect(jsonPath("$.drafts[*].id", contains((int) id)));
    }

    @Test
    void 고치는_요청에_상태를_바꾸는_값을_넣어도_상태가_바뀌지_않는다() throws Exception {
        long id = create(fields("제목", "still-draft", "요약", "본문"));

        Map<String, Object> body = fields("제목", "still-draft", "요약", "고친 본문");
        body.put("status", "PUBLISHED");
        body.put("published", true);
        body.put("publishedAt", "2026-01-01T00:00:00Z");
        update(id, body).andExpect(status().isOk());

        asAdmin(get("/api/admin/posts/" + id))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.content").value("고친 본문"));
        asReader(get("/api/posts/still-draft")).andExpect(status().isNotFound());
    }

    @Test
    void 없는_글을_고치면_404다() throws Exception {
        update(999999999L, fields("제목", "slug", "요약", "본문"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));
    }

    @Test
    void 고칠_때_다른_글과_슬러그가_겹치면_409다() throws Exception {
        create(fields("먼저 쓴 글", "taken", "요약", "본문"));
        long id = create(fields("제목", "mine", "요약", "본문"));

        update(id, fields("제목", "taken", "요약", "본문"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_DUPLICATED"));
    }

    // ---------- 태그 이름 규칙. 에디터(관리자 글 API)와 같다 ----------

    @Test
    void 이미_있는_태그와_대소문자만_다른_이름이면_기존_태그를_붙이고_표기는_기존_것이다() throws Exception {
        Map<String, Object> first = fields("첫 글", "first", "요약", "본문");
        first.put("tags", List.of("Spring Boot"));
        create(first);

        Map<String, Object> second = fields("둘째 글", "second", "요약", "본문");
        second.put("tags", List.of("spring boot", "SPRING BOOT"));
        withToken(post("/api/drafts").content(json(second)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tags", contains("Spring Boot")));

        // 태그가 새로 만들어지지 않았다
        asAdmin(get("/api/admin/tags")).andExpect(jsonPath("$.tags[*].name", contains("Spring Boot")));
    }

    @Test
    void 태그_이름의_앞뒤_공백은_지우고_사이의_연속_공백은_하나로_줄인다() throws Exception {
        Map<String, Object> body = fields("제목", "slug", "요약", "본문");
        body.put("tags", List.of("  GitHub   Actions  "));

        withToken(post("/api/drafts").content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tags", contains("GitHub Actions")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "a,b", "줄\n바꿈", "탭\t문자"})
    void 태그_이름이_규칙에_맞지_않으면_400이고_글이_만들어지지_않는다(String tagName) throws Exception {
        Map<String, Object> body = fields("제목", "bad-tag", "요약", "본문");
        body.put("tags", List.of("Spring", tagName));

        withToken(post("/api/drafts").content(json(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.field").value("tags"));

        withToken(get("/api/drafts")).andExpect(jsonPath("$.drafts", hasSize(0)));
    }

    @Test
    void 태그_이름이_50자를_넘으면_400이다() throws Exception {
        Map<String, Object> body = fields("제목", "long-tag", "요약", "본문");
        body.put("tags", List.of("가".repeat(51)));

        withToken(post("/api/drafts").content(json(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("tags"));
    }

    // ---------- 게시와 삭제는 할 방법이 없다 ----------

    @ParameterizedTest
    @CsvSource({
        "DELETE, /api/drafts/{id}",
        "PATCH, /api/drafts/{id}",
        "POST, /api/drafts/{id}",
        "POST, /api/drafts/{id}/publish",
        "PUT, /api/drafts/{id}/publish",
        "POST, /api/drafts/{id}/unpublish",
        "DELETE, /api/drafts/{id}/delete",
        "DELETE, /api/drafts"
    })
    void 초안_API에는_게시하거나_지우는_주소가_없다(String method, String path) throws Exception {
        long id = create(fields("제목", "no-way", "요약", "본문"));

        int status = withToken(request(HttpMethod.valueOf(method), path, id).content("{\"title\":\"제목\"}"))
                .andReturn()
                .getResponse()
                .getStatus();

        // 그런 주소가 없거나(404) 그 주소에 그 방법이 없다(405)
        assertThat(status).isIn(404, 405);
        // 글은 지워지지 않았고 초안 그대로다
        asAdmin(get("/api/admin/posts/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
        asReader(get("/api/posts/no-way")).andExpect(status().isNotFound());
    }

    // ---------- 도우미 ----------

    /** 맞는 토큰을 헤더에 넣은 요청을 보낸다. 쿠키와 CSRF 토큰은 넣지 않는다. */
    private ResultActions withToken(MockHttpServletRequestBuilder request) throws Exception {
        return withoutToken(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));
    }

    /** 토큰을 넣지 않은 요청을 보낸다. 헤더는 테스트가 직접 넣는다. */
    private ResultActions withoutToken(MockHttpServletRequestBuilder request) throws Exception {
        flushAndClear();
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8));
    }

    /** 관리자로 로그인했고 CSRF 토큰이 있는 요청을 보낸다. 초안 API로 할 수 없는 일(게시 등)에 쓴다. */
    private ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        flushAndClear();
        return mockMvc.perform(request.with(user("admin@draft-test.example").roles("ADMIN"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8));
    }

    /** 로그인하지 않은 독자의 요청을 보낸다. */
    private ResultActions asReader(MockHttpServletRequestBuilder request) throws Exception {
        flushAndClear();
        return mockMvc.perform(request);
    }

    /** 초안 API로 초안을 만들고 id를 돌려준다. */
    private long create(Map<String, Object> body) throws Exception {
        return idOf(contentOf(withToken(post("/api/drafts").content(json(body))).andExpect(status().isCreated())));
    }

    /** 초안 API로 초안을 고친다. */
    private ResultActions update(long id, Map<String, Object> body) throws Exception {
        return withToken(put("/api/drafts/" + id).content(json(body)));
    }

    /** 관리자 글 API로 게시한다. */
    private void publish(long id) throws Exception {
        asAdmin(post("/api/admin/posts/" + id + "/publish")).andExpect(status().isOk());
    }

    /** 글의 지금 버전을 관리자 글 API로 읽는다. 초안 API의 응답에는 버전이 없다. */
    private long versionOf(long id) throws Exception {
        String response = contentOf(asAdmin(get("/api/admin/posts/" + id)).andExpect(status().isOk()));
        return ((Number) JsonPath.read(response, "$.version")).longValue();
    }

    /** 제목, 슬러그, 요약, 본문이 든 요청 본문. 태그는 받은 Map에 더 넣는다. */
    private static Map<String, Object> fields(String title, String slug, String summary, String content) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("slug", slug);
        body.put("summary", summary);
        body.put("content", content);
        return body;
    }

    private String json(Map<String, Object> body) {
        return jsonMapper.writeValueAsString(body);
    }

    private static String contentOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static long idOf(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    /** 쌓아 둔 변경을 DB에 보내고 메모리의 엔티티를 비운다. 그래야 다음 요청이 DB에서 다시 읽는다. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
