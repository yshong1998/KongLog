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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/**
 * 관리자 글 API(/api/admin/posts, /api/admin/tags)를 실제 DB에 대고 확인한다.
 *
 * <p>권한 검사와 CSRF 검사를 거치게 해서 부른다. 따로 적지 않은 요청은 관리자로 로그인했고 CSRF 토큰이 있는
 * 요청이다. 세션 쿠키로 로그인하는 과정 자체는 AuthApiTest가 확인한다.
 *
 * <p>테스트마다 트랜잭션을 되돌리므로 DB에 데이터가 남지 않는다. 요청을 보내기 전마다 메모리의 엔티티를 비워서,
 * 요청이 앞 요청의 결과를 DB에서 다시 읽게 한다.
 */
@SpringBootTest
@Transactional
class AdminPostApiTest {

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

    // ---------- 목록 ----------

    @Test
    void 목록은_초안을_포함한_전체를_마지막_수정_시각_최신순으로_내려준다() throws Exception {
        long first = create(fields("첫 글", "first", "요약", "본문"));
        long second = create(fields("둘째 글", "second", "요약", "본문"));
        long third = create(fields("셋째 글", "third", "요약", "본문"));
        publish(second);
        // 가장 먼저 만든 글을 고친다. 방금 고친 글이 맨 위로 온다.
        update(first, fields("첫 글 고침", "first", "요약", "본문"), versionOf(first));

        asAdmin(get("/api/admin/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posts[*].id", contains((int) first, (int) second, (int) third)))
                .andExpect(jsonPath("$.posts[*].status", contains("DRAFT", "PUBLISHED", "DRAFT")))
                .andExpect(jsonPath("$.posts[0].title").value("첫 글 고침"));
    }

    @Test
    void 목록의_글에는_id_제목_슬러그_상태_태그_마지막_수정_시각_발행일이_있고_본문은_없다() throws Exception {
        Map<String, Object> body = fields("JPA N+1 문제", "jpa-n-plus-one", "요약", "# 본문");
        body.put("tags", List.of("Spring", "JPA"));
        long id = create(body);
        publish(id);

        String response = contentOf(asAdmin(get("/api/admin/posts")).andExpect(status().isOk()));

        Map<String, Object> post = JsonPath.read(response, "$.posts[0]");
        assertThat(post).containsOnlyKeys("id", "title", "slug", "status", "tags", "updatedAt", "publishedAt");
        assertThat(post)
                .containsEntry("id", (int) id)
                .containsEntry("title", "JPA N+1 문제")
                .containsEntry("slug", "jpa-n-plus-one")
                .containsEntry("status", "PUBLISHED")
                // 태그는 이름순이다
                .containsEntry("tags", List.of("JPA", "Spring"));
        assertThat(post.get("updatedAt")).isNotNull();
        assertThat(post.get("publishedAt")).isNotNull();
    }

    @Test
    void 목록을_상태로_거를_수_있다() throws Exception {
        long draft = create(fields("초안", "draft", "요약", "본문"));
        long published = create(fields("게시 글", "published", "요약", "본문"));
        publish(published);

        asAdmin(get("/api/admin/posts").param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posts[*].id", contains((int) draft)));
        asAdmin(get("/api/admin/posts").param("status", "PUBLISHED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posts[*].id", contains((int) published)));
    }

    @Test
    void 목록의_상태_값이_틀리면_400이다() throws Exception {
        asAdmin(get("/api/admin/posts").param("status", "draft")).andExpect(status().isBadRequest());
    }

    @Test
    void 글이_없으면_목록이_비어_있다() throws Exception {
        asAdmin(get("/api/admin/posts")).andExpect(status().isOk()).andExpect(jsonPath("$.posts", hasSize(0)));
    }

    // ---------- 만들기 ----------

    @Test
    void 제목만_있어도_초안으로_만들어진다() throws Exception {
        asAdmin(post("/api/admin/posts").content(json(Map.of("title", "제목만 있는 글"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.title").value("제목만 있는 글"))
                .andExpect(jsonPath("$.slug", nullValue()))
                .andExpect(jsonPath("$.summary").value(""))
                .andExpect(jsonPath("$.content").value(""))
                .andExpect(jsonPath("$.tags", hasSize(0)))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt", nullValue()))
                .andExpect(jsonPath("$.editedAt", nullValue()))
                .andExpect(jsonPath("$.updatedAt", notNullValue()))
                .andExpect(jsonPath("$.version").isNumber());
    }

    @Test
    void 모든_칸을_넣어_만든_글을_다시_읽으면_그대로다() throws Exception {
        String content = "# 문제\n\n조회가 글 수만큼 더 나갔어요.\n\n```java\nList<Post> posts;\n```\n";
        Map<String, Object> body = fields("JPA N+1 문제", "jpa-n-plus-one", "조회가 글 수만큼 더 나갔어요.", content);
        body.put("tags", List.of("Spring", "JPA"));

        String created = contentOf(asAdmin(post("/api/admin/posts").content(json(body)))
                .andExpect(status().isCreated()));
        long id = idOf(created);

        String read = contentOf(asAdmin(get("/api/admin/posts/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("JPA N+1 문제"))
                .andExpect(jsonPath("$.slug").value("jpa-n-plus-one"))
                .andExpect(jsonPath("$.summary").value("조회가 글 수만큼 더 나갔어요."))
                // 본문은 마크다운 원문 그대로다
                .andExpect(jsonPath("$.content").value(content))
                // 태그는 이름순이다
                .andExpect(jsonPath("$.tags", contains("JPA", "Spring")))
                .andExpect(jsonPath("$.status").value("DRAFT")));

        // 만들 때 받은 응답과 다시 읽은 응답이 같다. 시각도 같다.
        assertThat(jsonMapper.readTree(read)).isEqualTo(jsonMapper.readTree(created));
    }

    @Test
    void 만들_때_상태를_넣어도_초안이고_독자에게_보이지_않는다() throws Exception {
        Map<String, Object> body = fields("게시하려던 글", "sneaky", "요약", "본문");
        body.put("status", "PUBLISHED");
        body.put("publishedAt", "2026-11-18T00:00:00Z");

        asAdmin(post("/api/admin/posts").content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt", nullValue()));

        asReader(get("/api/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
        asReader(get("/api/posts/sneaky")).andExpect(status().isNotFound());
    }

    @Test
    void 제목과_요약은_앞뒤_공백을_지우고_본문은_받은_그대로_저장한다() throws Exception {
        asAdmin(post("/api/admin/posts").content(json(fields("  제목  ", "trim", "\n 요약 \t", "\n 본문 \n"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("제목"))
                .andExpect(jsonPath("$.summary").value("요약"))
                .andExpect(jsonPath("$.content").value("\n 본문 \n"));
    }

    @Test
    void 이미_있는_태그와_대소문자만_다른_이름을_넣으면_기존_태그를_붙인다() throws Exception {
        Map<String, Object> first = fields("첫 글", "first", "요약", "본문");
        first.put("tags", List.of("Spring", "GitHub Actions"));
        create(first);

        Map<String, Object> second = fields("둘째 글", "second", "요약", "본문");
        // 대소문자가 다르고, 공백이 여러 개이고, 한 요청 안에 같은 태그가 두 번 있다.
        second.put("tags", List.of("SPRING", "spring", " github   actions "));
        asAdmin(post("/api/admin/posts").content(json(second)))
                .andExpect(status().isCreated())
                // 표기는 처음 만든 것을 유지한다
                .andExpect(jsonPath("$.tags", contains("GitHub Actions", "Spring")));

        asAdmin(get("/api/admin/tags"))
                .andExpect(jsonPath("$.tags[*].name", contains("GitHub Actions", "Spring")));
    }

    @Test
    void 다른_글이_쓰는_슬러그로_만들면_409다() throws Exception {
        create(fields("첫 글", "same-slug", "요약", "본문"));

        asAdmin(post("/api/admin/posts").content(json(fields("둘째 글", "same-slug", "", ""))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_DUPLICATED"));
    }

    @Test
    void 슬러그가_없는_초안은_여러_개_만들_수_있다() throws Exception {
        asAdmin(post("/api/admin/posts").content(json(Map.of("title", "첫 초안")))).andExpect(status().isCreated());
        asAdmin(post("/api/admin/posts").content(json(fields("둘째 초안", "", "", ""))))
                .andExpect(status().isCreated())
                // 빈 문자열로 보낸 슬러그는 "없음"이다
                .andExpect(jsonPath("$.slug", nullValue()));
    }

    // ---------- 읽기 ----------

    @Test
    void 없는_글을_읽으면_404다() throws Exception {
        asAdmin(get("/api/admin/posts/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
    }

    @Test
    void 글_번호가_숫자가_아니면_400이다() throws Exception {
        asAdmin(get("/api/admin/posts/jpa-n-plus-one")).andExpect(status().isBadRequest());
    }

    // ---------- 고치기 ----------

    @Test
    void 고치면_제목_슬러그_요약_본문_태그가_바뀌고_버전과_마지막_수정_시각이_달라진다() throws Exception {
        Map<String, Object> body = fields("처음 제목", "before", "처음 요약", "처음 본문");
        body.put("tags", List.of("Spring", "JPA"));
        String created = contentOf(asAdmin(post("/api/admin/posts").content(json(body))));
        long id = idOf(created);
        long version = versionOf(created);

        Map<String, Object> changed = fields("고친 제목", "after", "고친 요약", "고친 본문");
        changed.put("tags", List.of("JPA", "Hibernate"));
        changed.put("version", version);
        String updated = contentOf(asAdmin(put("/api/admin/posts/" + id).content(json(changed)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("고친 제목"))
                .andExpect(jsonPath("$.slug").value("after"))
                .andExpect(jsonPath("$.summary").value("고친 요약"))
                .andExpect(jsonPath("$.content").value("고친 본문"))
                .andExpect(jsonPath("$.tags", contains("Hibernate", "JPA")))
                .andExpect(jsonPath("$.status").value("DRAFT")));

        assertThat(versionOf(updated)).isNotEqualTo(version);
        assertThat(updatedAtOf(updated)).isNotEqualTo(updatedAtOf(created));
        // 고칠 때 받은 응답과 다시 읽은 응답이 같다.
        String read = contentOf(asAdmin(get("/api/admin/posts/" + id)));
        assertThat(jsonMapper.readTree(read)).isEqualTo(jsonMapper.readTree(updated));
    }

    @Test
    void 태그만_바꿔도_버전이_달라진다() throws Exception {
        long id = create(fields("제목", "tag-only", "요약", "본문"));
        long version = versionOf(id);

        Map<String, Object> changed = fields("제목", "tag-only", "요약", "본문");
        changed.put("tags", List.of("Spring"));
        String updated = contentOf(update(id, changed, version).andExpect(status().isOk()));

        assertThat(versionOf(updated)).isNotEqualTo(version);
    }

    @Test
    void 바뀐_것이_없으면_버전과_마지막_수정_시각이_그대로다() throws Exception {
        Map<String, Object> body = fields("제목", "no-change", "요약", "본문");
        body.put("tags", List.of("Spring"));
        String created = contentOf(asAdmin(post("/api/admin/posts").content(json(body))));
        long id = idOf(created);

        // 태그의 대소문자만 다르게 보낸다. 같은 태그라서 바뀐 것이 아니다.
        Map<String, Object> same = fields("제목", "no-change", "요약", "본문");
        same.put("tags", List.of("spring"));
        String updated = contentOf(update(id, same, versionOf(created)).andExpect(status().isOk()));

        assertThat(jsonMapper.readTree(updated)).isEqualTo(jsonMapper.readTree(created));
    }

    @Test
    void 읽은_뒤에_글이_바뀌었으면_옛_버전으로_고칠_때_409이고_저장되지_않는다() throws Exception {
        long id = create(fields("제목", "conflict", "요약", "처음 본문"));
        long versionWhenRead = versionOf(id);
        // 에디터를 연 뒤에 다른 요청이 같은 글을 고쳤다.
        String byOther = contentOf(update(id, fields("제목", "conflict", "요약", "다른 요청이 고친 본문"), versionWhenRead)
                .andExpect(status().isOk()));

        update(id, fields("제목", "conflict", "요약", "에디터가 고친 본문"), versionWhenRead)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"))
                // 지금 버전을 알려 준다
                .andExpect(jsonPath("$.currentVersion").value(versionOf(byOther)));

        asAdmin(get("/api/admin/posts/" + id))
                .andExpect(jsonPath("$.content").value("다른 요청이 고친 본문"))
                .andExpect(jsonPath("$.version").value(versionOf(byOther)));
    }

    @Test
    void 덮어쓰기를_고르면_옛_버전이어도_저장된다() throws Exception {
        long id = create(fields("제목", "overwrite", "요약", "처음 본문"));
        long versionWhenRead = versionOf(id);
        update(id, fields("제목", "overwrite", "요약", "다른 요청이 고친 본문"), versionWhenRead);

        Map<String, Object> body = fields("제목", "overwrite", "요약", "에디터가 고친 본문");
        body.put("version", versionWhenRead);
        asAdmin(put("/api/admin/posts/" + id).param("overwrite", "true").content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("에디터가 고친 본문"));

        // 덮어쓸 때는 버전을 빼도 된다
        asAdmin(put("/api/admin/posts/" + id)
                        .param("overwrite", "true")
                        .content(json(fields("제목", "overwrite", "요약", "버전 없이 덮어쓴 본문"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("버전 없이 덮어쓴 본문"));
    }

    @Test
    void 버전_없이_고치면_400이다() throws Exception {
        long id = create(fields("제목", "no-version", "요약", "본문"));

        asAdmin(put("/api/admin/posts/" + id).content(json(fields("고친 제목", "no-version", "요약", "본문"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.field").value("version"));

        asAdmin(get("/api/admin/posts/" + id)).andExpect(jsonPath("$.title").value("제목"));
    }

    @Test
    void 고치기_요청에_상태를_넣어도_상태가_바뀌지_않는다() throws Exception {
        long id = create(fields("제목", "status-ignored", "요약", "본문"));

        Map<String, Object> body = fields("고친 제목", "status-ignored", "요약", "본문");
        body.put("status", "PUBLISHED");
        update(id, body, versionOf(id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt", nullValue()));

        asReader(get("/api/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
    }

    @Test
    void 고칠_때_뺀_칸은_비운다() throws Exception {
        Map<String, Object> body = fields("제목", "to-be-emptied", "요약", "본문");
        body.put("tags", List.of("Spring"));
        long id = create(body);

        Map<String, Object> onlyTitle = new LinkedHashMap<>();
        onlyTitle.put("title", "제목만 보냄");
        onlyTitle.put("version", versionOf(id));
        asAdmin(put("/api/admin/posts/" + id).content(json(onlyTitle)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("제목만 보냄"))
                .andExpect(jsonPath("$.slug", nullValue()))
                .andExpect(jsonPath("$.summary").value(""))
                .andExpect(jsonPath("$.content").value(""))
                .andExpect(jsonPath("$.tags", hasSize(0)));
    }

    @Test
    void 다른_글이_쓰는_슬러그로_고치면_409다() throws Exception {
        create(fields("첫 글", "taken", "요약", "본문"));
        long id = create(fields("둘째 글", "mine", "요약", "본문"));

        update(id, fields("둘째 글", "taken", "요약", "본문"), versionOf(id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_DUPLICATED"));

        asAdmin(get("/api/admin/posts/" + id)).andExpect(jsonPath("$.slug").value("mine"));
    }

    @Test
    void 게시_글의_슬러그_요약_본문은_비울_수_없다() throws Exception {
        long id = create(fields("제목", "published", "요약", "본문"));
        publish(id);

        update(id, fields("제목", "published", " ", ""), versionOf(id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_FOR_PUBLISH"))
                .andExpect(jsonPath("$.missing", contains("summary", "content")));

        asAdmin(get("/api/admin/posts/" + id)).andExpect(jsonPath("$.summary").value("요약"));
    }

    @Test
    void 게시_글도_고칠_수_있고_고친_내용이_독자에게_보인다() throws Exception {
        long id = create(fields("처음 제목", "published", "요약", "본문"));
        publish(id);

        update(id, fields("고친 제목", "new-address", "요약", "본문"), versionOf(id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        asReader(get("/api/posts/new-address"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("고친 제목"));
        // 슬러그를 바꾸면 이전 주소는 없는 주소가 된다
        asReader(get("/api/posts/published")).andExpect(status().isNotFound());
    }

    @Test
    void 없는_글을_고치면_404다() throws Exception {
        update(999999, fields("제목", "nothing", "요약", "본문"), 0)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
    }

    // ---------- 수정일 ----------

    @Test
    void 한_번도_게시하지_않은_초안은_본문을_고쳐도_수정일이_없다() throws Exception {
        long id = create(fields("제목", "draft", "요약", "처음 본문"));

        update(id, fields("제목", "draft", "요약", "고친 본문"), versionOf(id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editedAt", nullValue()));
    }

    @Test
    void 게시_글의_본문을_고치면_수정일이_기록되고_독자에게도_보인다() throws Exception {
        long id = create(fields("제목", "edited", "요약", "처음 본문"));
        publish(id);

        String updated = contentOf(update(id, fields("제목", "edited", "요약", "고친 본문"), versionOf(id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editedAt", notNullValue())));

        String editedAt = JsonPath.read(updated, "$.editedAt");
        asReader(get("/api/posts/edited")).andExpect(jsonPath("$.editedAt").value(editedAt));
    }

    @Test
    void 게시_글의_제목_요약_태그만_고치면_수정일이_없다() throws Exception {
        long id = create(fields("제목", "not-edited", "요약", "본문"));
        publish(id);

        Map<String, Object> body = fields("고친 제목", "not-edited", "고친 요약", "본문");
        body.put("tags", List.of("Spring"));
        update(id, body, versionOf(id)).andExpect(status().isOk()).andExpect(jsonPath("$.editedAt", nullValue()));
    }

    @Test
    void 게시를_취소한_동안_본문을_고쳐도_수정일이_기록된다() throws Exception {
        long id = create(fields("제목", "edited-while-unpublished", "요약", "처음 본문"));
        publish(id);
        unpublish(id);

        update(id, fields("제목", "edited-while-unpublished", "요약", "고친 본문"), versionOf(id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editedAt", notNullValue()));

        // 다시 게시하면 독자는 처음 발행일과 함께 수정일을 본다.
        publish(id);
        asReader(get("/api/posts/edited-while-unpublished")).andExpect(jsonPath("$.editedAt", notNullValue()));
    }

    // ---------- 게시와 게시 취소 ----------

    @Test
    void 게시하면_독자용_목록과_상세에_나온다() throws Exception {
        Map<String, Object> body = fields("게시할 글", "to-publish", "요약", "본문");
        body.put("tags", List.of("Spring"));
        long id = create(body);
        asReader(get("/api/posts")).andExpect(jsonPath("$.posts", hasSize(0)));

        asAdmin(post("/api/admin/posts/" + id + "/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt", notNullValue()));

        asReader(get("/api/posts"))
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.posts[0].slug").value("to-publish"));
        asReader(get("/api/posts/to-publish")).andExpect(status().isOk());
        asReader(get("/api/tags")).andExpect(jsonPath("$.tags[0].name").value("Spring"));
    }

    @Test
    void 슬러그_요약_본문_중_빈_것이_있으면_게시할_수_없다() throws Exception {
        long id = create(Map.of("title", "제목만 있는 글"));

        asAdmin(post("/api/admin/posts/" + id + "/publish"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_FOR_PUBLISH"))
                .andExpect(jsonPath("$.missing", contains("slug", "summary", "content")));

        asAdmin(get("/api/admin/posts/" + id)).andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void 게시를_취소하면_독자용_목록과_상세와_태그의_글_수에서_사라진다() throws Exception {
        Map<String, Object> body = fields("게시했던 글", "unpublished", "요약", "본문");
        body.put("tags", List.of("Spring"));
        long id = create(body);
        publish(id);

        asAdmin(post("/api/admin/posts/" + id + "/unpublish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        asReader(get("/api/posts"))
                .andExpect(jsonPath("$.totalCount").value(0))
                .andExpect(jsonPath("$.posts", hasSize(0)));
        asReader(get("/api/posts").param("tag", "Spring")).andExpect(jsonPath("$.posts", hasSize(0)));
        asReader(get("/api/posts/unpublished")).andExpect(status().isNotFound());
        // 게시 글이 없는 태그는 독자용 태그 목록에 나오지 않는다
        asReader(get("/api/tags")).andExpect(jsonPath("$.tags", hasSize(0)));
        // 관리자 목록에는 초안으로 남아 있다
        asAdmin(get("/api/admin/posts").param("status", "DRAFT"))
                .andExpect(jsonPath("$.posts[*].id", contains((int) id)));
    }

    @Test
    void 게시를_취소했다가_다시_게시해도_발행일은_처음_게시한_날이다() throws Exception {
        long id = create(fields("제목", "republished", "요약", "본문"));
        String firstPublish = contentOf(publish(id));
        String publishedAt = JsonPath.read(firstPublish, "$.publishedAt");

        // 게시를 취소해도 발행일은 남는다
        unpublish(id).andExpect(jsonPath("$.publishedAt").value(publishedAt));
        // 발행일과 마지막 수정 시각이 달라질 만큼 기다린다. 다시 게시할 때 발행일을 새로 적는다면 값이 달라진다.
        Thread.sleep(5);
        String secondPublish = contentOf(publish(id).andExpect(jsonPath("$.publishedAt").value(publishedAt)));

        assertThat(updatedAtOf(secondPublish)).isNotEqualTo(updatedAtOf(firstPublish));
        asReader(get("/api/posts/republished")).andExpect(jsonPath("$.publishedAt").value(publishedAt));
    }

    @Test
    void 게시와_게시_취소는_버전을_바꾼다() throws Exception {
        long id = create(fields("제목", "versioned", "요약", "본문"));
        long created = versionOf(id);

        long published = versionOf(contentOf(publish(id)));
        long unpublished = versionOf(contentOf(unpublish(id)));

        assertThat(published).isNotEqualTo(created);
        assertThat(unpublished).isNotEqualTo(published);
    }

    @Test
    void 이미_게시된_글을_게시하거나_초안을_게시_취소해도_아무것도_바뀌지_않는다() throws Exception {
        long id = create(fields("제목", "twice", "요약", "본문"));
        String draft = contentOf(asAdmin(get("/api/admin/posts/" + id)));

        String unpublishedDraft = contentOf(unpublish(id));
        assertThat(jsonMapper.readTree(unpublishedDraft)).isEqualTo(jsonMapper.readTree(draft));

        String published = contentOf(publish(id));
        String publishedAgain = contentOf(publish(id));
        assertThat(jsonMapper.readTree(publishedAgain)).isEqualTo(jsonMapper.readTree(published));
    }

    @Test
    void 없는_글을_게시하거나_게시_취소하면_404다() throws Exception {
        asAdmin(post("/api/admin/posts/999999/publish"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
        asAdmin(post("/api/admin/posts/999999/unpublish"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
    }

    // ---------- 삭제 ----------

    @Test
    void 삭제하면_204이고_관리자와_독자_어느_쪽에서도_읽을_수_없다() throws Exception {
        Map<String, Object> body = fields("지울 글", "to-delete", "요약", "본문");
        body.put("tags", List.of("Spring"));
        long id = create(body);
        publish(id);

        asAdmin(delete("/api/admin/posts/" + id)).andExpect(status().isNoContent());

        asAdmin(get("/api/admin/posts/" + id)).andExpect(status().isNotFound());
        asAdmin(get("/api/admin/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
        asReader(get("/api/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
        asReader(get("/api/posts/to-delete")).andExpect(status().isNotFound());
        // 글에 붙어 있던 태그는 남는다. 다음 글을 쓸 때 추천된다.
        asAdmin(get("/api/admin/tags")).andExpect(jsonPath("$.tags[*].name", contains("Spring")));
        // 지운 글의 슬러그는 다시 쓸 수 있다
        asAdmin(post("/api/admin/posts").content(json(fields("새 글", "to-delete", "", ""))))
                .andExpect(status().isCreated());
    }

    @Test
    void 초안도_삭제할_수_있다() throws Exception {
        long id = create(Map.of("title", "지울 초안"));

        asAdmin(delete("/api/admin/posts/" + id)).andExpect(status().isNoContent());

        asAdmin(get("/api/admin/posts/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void 없는_글을_삭제하면_404다() throws Exception {
        asAdmin(delete("/api/admin/posts/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
    }

    // ---------- 전체 태그 ----------

    @Test
    void 전체_태그에는_초안에만_붙은_태그도_이름순으로_나온다() throws Exception {
        Map<String, Object> draft = fields("초안", "draft", "요약", "본문");
        draft.put("tags", List.of("Kubernetes"));
        create(draft);
        Map<String, Object> published = fields("게시 글", "published", "요약", "본문");
        published.put("tags", List.of("Spring", "GitHub Actions"));
        publish(create(published));

        asAdmin(get("/api/admin/tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[*].name", contains("GitHub Actions", "Kubernetes", "Spring")));
        // 독자용 태그 목록에는 초안에만 붙은 태그가 없다
        asReader(get("/api/tags")).andExpect(jsonPath("$.tags[*].name", not(hasItem("Kubernetes"))));
    }

    @Test
    void 전체_태그의_태그에는_이름과_글_수만_있다() throws Exception {
        create(tagged("초안", "draft", "Spring"));

        String response = contentOf(asAdmin(get("/api/admin/tags")).andExpect(status().isOk()));

        Map<String, Object> tag = JsonPath.read(response, "$.tags[0]");
        assertThat(tag).containsOnlyKeys("name", "postCount");
        assertThat(tag).containsEntry("name", "Spring").containsEntry("postCount", 1);
    }

    @Test
    void 전체_태그의_글_수에는_초안도_센다() throws Exception {
        create(tagged("첫 초안", "draft-1", "Kubernetes", "Spring"));
        create(tagged("둘째 초안", "draft-2", "Kubernetes"));
        publish(create(tagged("게시 글", "published", "Spring", "React")));

        // Kubernetes는 초안에만, React는 게시 글에만, Spring은 양쪽에 붙어 있다
        asAdmin(get("/api/admin/tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[*].name", contains("Kubernetes", "React", "Spring")))
                .andExpect(jsonPath("$.tags[*].postCount", contains(2, 1, 2)));
        // 독자용 태그 목록은 지금처럼 게시 글만 센다
        asReader(get("/api/tags"))
                .andExpect(jsonPath("$.tags[*].name", contains("React", "Spring")))
                .andExpect(jsonPath("$.tags[*].postCount", contains(1, 1)));
    }

    @Test
    void 글을_지우면_전체_태그의_글_수가_줄고_붙은_글이_없으면_0이다() throws Exception {
        long first = create(tagged("첫 글", "first", "Spring"));
        long second = create(tagged("둘째 글", "second", "Spring"));

        asAdmin(delete("/api/admin/posts/" + first)).andExpect(status().isNoContent());
        asAdmin(get("/api/admin/tags"))
                .andExpect(jsonPath("$.tags[*].name", contains("Spring")))
                .andExpect(jsonPath("$.tags[*].postCount", contains(1)));

        asAdmin(delete("/api/admin/posts/" + second)).andExpect(status().isNoContent());
        asAdmin(get("/api/admin/tags"))
                .andExpect(jsonPath("$.tags[*].name", contains("Spring")))
                .andExpect(jsonPath("$.tags[*].postCount", contains(0)));
    }

    @Test
    void 글에서_태그를_빼면_전체_태그의_글_수가_줄어든다() throws Exception {
        long id = create(tagged("글", "post", "Spring", "JPA"));

        update(id, tagged("글", "post", "JPA"), versionOf(id)).andExpect(status().isOk());

        asAdmin(get("/api/admin/tags"))
                .andExpect(jsonPath("$.tags[*].name", contains("JPA", "Spring")))
                .andExpect(jsonPath("$.tags[*].postCount", contains(1, 0)));
    }

    @Test
    void 태그가_없으면_전체_태그가_비어_있다() throws Exception {
        asAdmin(get("/api/admin/tags")).andExpect(status().isOk()).andExpect(jsonPath("$.tags", hasSize(0)));
    }

    // ---------- 입력 확인 ----------

    @ParameterizedTest
    @ValueSource(
            strings = {
                "JPA-N-Plus-One", // 대문자
                "jpa n plus one", // 공백
                "jpa_n_plus_one", // 밑줄
                "-jpa", // 하이픈으로 시작
                "jpa-", // 하이픈으로 끝
                "jpa--n", // 하이픈이 이어짐
                "jpa/n", // 주소를 나누는 글자
                "한글-슬러그", // 영문이 아님
                " ", // 공백만
                " jpa" // 앞에 공백. 지우고 저장하지 않는다
            })
    void 규칙에_맞지_않는_슬러그는_400이다(String slug) throws Exception {
        asAdmin(post("/api/admin/posts").content(json(fields("제목", slug, "", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.field").value("slug"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "7", "jpa", "jpa-n-plus-one", "2026-12-09-first-post", "spring-boot-4"})
    void 영문_소문자와_숫자를_하이픈_하나로_이은_슬러그는_쓸_수_있다(String slug) throws Exception {
        asAdmin(post("/api/admin/posts").content(json(fields("제목", slug, "", ""))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value(slug));
    }

    @Test
    void 제목이_없거나_비어_있으면_400이다() throws Exception {
        for (String body : List.of("{}", "{\"title\":null}", "{\"title\":\"\"}", "{\"title\":\"  \\n \"}")) {
            asAdmin(post("/api/admin/posts").content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                    .andExpect(jsonPath("$.field").value("title"));
        }
    }

    @Test
    void 제목은_200자까지_요약은_500자까지다() throws Exception {
        // 길이는 글자 수로 센다. 한글도 이모지도 1자다.
        asAdmin(post("/api/admin/posts").content(json(fields("가".repeat(199) + "😀", null, "나".repeat(500), ""))))
                .andExpect(status().isCreated());

        asAdmin(post("/api/admin/posts").content(json(fields("가".repeat(201), null, "", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("title"));
        asAdmin(post("/api/admin/posts").content(json(fields("제목", null, "나".repeat(501), ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("summary"));
    }

    @Test
    void 제목에는_줄바꿈과_탭을_쓸_수_없고_요약에는_쓸_수_있다() throws Exception {
        asAdmin(post("/api/admin/posts").content(json(fields("첫 줄\n둘째 줄", null, "", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("title"));

        asAdmin(post("/api/admin/posts").content(json(fields("제목", null, "첫 줄\n둘째 줄\t끝", ""))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary").value("첫 줄\n둘째 줄\t끝"));
    }

    @Test
    void null_글자가_든_값은_500이_아니라_400이다() throws Exception {
        asAdmin(post("/api/admin/posts").content(json(fields("제\u0000목", null, "", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("title"));
        asAdmin(post("/api/admin/posts").content(json(fields("제목", null, "요\u0000약", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("summary"));
        asAdmin(post("/api/admin/posts").content(json(fields("제목", null, "", "본\u0000문"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("content"));
    }

    @Test
    void 이름_규칙에_맞지_않는_태그가_있으면_400이고_다른_태그도_만들어지지_않는다() throws Exception {
        for (String invalid : Arrays.asList("", "   ", "a,b", "줄\n바꿈", "가".repeat(51), null)) {
            Map<String, Object> body = fields("제목", null, "", "");
            body.put("tags", Arrays.asList("Spring", invalid));

            asAdmin(post("/api/admin/posts").content(json(body)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                    .andExpect(jsonPath("$.field").value("tags"));
        }

        asAdmin(get("/api/admin/tags")).andExpect(jsonPath("$.tags", hasSize(0)));
        asAdmin(get("/api/admin/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
    }

    @Test
    void 고칠_때도_같은_입력_규칙을_적용한다() throws Exception {
        long id = create(fields("제목", "valid", "요약", "본문"));

        update(id, fields("제목", "Not Valid", "요약", "본문"), versionOf(id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("slug"));
        update(id, fields(" ", "valid", "요약", "본문"), versionOf(id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("title"));
    }

    @Test
    void 본문이_JSON이_아니면_400이다() throws Exception {
        asAdmin(post("/api/admin/posts").content("{\"title\":")).andExpect(status().isBadRequest());
    }

    // ---------- 오류 응답 ----------

    @Test
    void 오류_응답에는_공통_칸과_code와_message가_있고_해당하지_않는_칸은_없다() throws Exception {
        long id = create(fields("제목", "error-shape", "요약", "본문"));
        long version = versionOf(id);
        update(id, fields("고친 제목", "error-shape", "요약", "본문"), version);

        String error = contentOf(update(id, fields("또 고친 제목", "error-shape", "요약", "본문"), version)
                .andExpect(status().isConflict()));

        Map<String, Object> body = JsonPath.read(error, "$");
        // field와 missing은 이 오류에 해당하지 않아서 없다.
        assertThat(body)
                .containsOnlyKeys("timestamp", "status", "error", "path", "code", "message", "currentVersion");
        assertThat(body)
                .containsEntry("status", 409)
                .containsEntry("error", "Conflict")
                .containsEntry("path", "/api/admin/posts/" + id)
                .containsEntry("code", "VERSION_CONFLICT");
        assertThat((String) body.get("message")).isNotBlank();
    }

    // ---------- 권한 ----------

    @ParameterizedTest
    @CsvSource({
        "GET, /api/admin/posts",
        "POST, /api/admin/posts",
        "GET, /api/admin/posts/1",
        "PUT, /api/admin/posts/1",
        "POST, /api/admin/posts/1/publish",
        "POST, /api/admin/posts/1/unpublish",
        "DELETE, /api/admin/posts/1",
        "GET, /api/admin/tags"
    })
    void 로그인하지_않고_부르면_401이다(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/admin/posts",
        "POST, /api/admin/posts",
        "GET, /api/admin/posts/1",
        "PUT, /api/admin/posts/1",
        "POST, /api/admin/posts/1/publish",
        "POST, /api/admin/posts/1/unpublish",
        "DELETE, /api/admin/posts/1",
        "GET, /api/admin/tags"
    })
    void 관리자가_아닌_회원이_부르면_403이다(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .with(user("member@admin-post-test.example").roles("MEMBER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 관리자여도_CSRF_토큰_없이_내용을_바꾸는_요청은_403이고_글이_만들어지지_않는다() throws Exception {
        mockMvc.perform(post("/api/admin/posts")
                        .with(user("admin@admin-post-test.example").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isForbidden());

        asAdmin(get("/api/admin/posts")).andExpect(jsonPath("$.posts", hasSize(0)));
    }

    // ---------- 도우미 ----------

    /** 관리자로 로그인했고 CSRF 토큰이 있는 요청을 보낸다. */
    private ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        flushAndClear();
        return mockMvc.perform(request.with(user("admin@admin-post-test.example").roles("ADMIN"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8));
    }

    /** 로그인하지 않은 독자의 요청을 보낸다. */
    private ResultActions asReader(MockHttpServletRequestBuilder request) throws Exception {
        flushAndClear();
        return mockMvc.perform(request);
    }

    /** 글을 만들고 id를 돌려준다. */
    private long create(Map<String, Object> body) throws Exception {
        return idOf(contentOf(asAdmin(post("/api/admin/posts").content(json(body))).andExpect(status().isCreated())));
    }

    /** 글을 고친다. 버전을 본문에 넣어 보낸다. */
    private ResultActions update(long id, Map<String, Object> body, long version) throws Exception {
        Map<String, Object> withVersion = new LinkedHashMap<>(body);
        withVersion.put("version", version);
        return asAdmin(put("/api/admin/posts/" + id).content(json(withVersion)));
    }

    private ResultActions publish(long id) throws Exception {
        return asAdmin(post("/api/admin/posts/" + id + "/publish")).andExpect(status().isOk());
    }

    private ResultActions unpublish(long id) throws Exception {
        return asAdmin(post("/api/admin/posts/" + id + "/unpublish")).andExpect(status().isOk());
    }

    /** 글의 지금 버전을 읽는다. */
    private long versionOf(long id) throws Exception {
        return versionOf(contentOf(asAdmin(get("/api/admin/posts/" + id)).andExpect(status().isOk())));
    }

    /** 요약과 본문을 채우고 태그를 붙인 요청 본문. */
    private static Map<String, Object> tagged(String title, String slug, String... tags) {
        Map<String, Object> body = fields(title, slug, "요약", "본문");
        body.put("tags", List.of(tags));
        return body;
    }

    /** 제목, 슬러그, 요약, 본문이 든 요청 본문. 태그나 버전은 받은 Map에 더 넣는다. null인 칸은 넣지 않는다. */
    private static Map<String, Object> fields(String title, String slug, String summary, String content) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        if (slug != null) {
            body.put("slug", slug);
        }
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

    private static long versionOf(String response) {
        return ((Number) JsonPath.read(response, "$.version")).longValue();
    }

    private static String updatedAtOf(String response) {
        return JsonPath.read(response, "$.updatedAt");
    }

    /** 쌓아 둔 변경을 DB에 보내고 메모리의 엔티티를 비운다. 그래야 다음 요청이 DB에서 다시 읽는다. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
