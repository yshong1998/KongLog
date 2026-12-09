package my.konglog.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import my.konglog.member.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 로그인, 로그아웃, 내 정보, 권한 규칙, CSRF 검사를 확인한다.
 *
 * <p>서버를 실제로 띄우고 HTTP로 부른다. 세션 쿠키, 세션이 DB에 저장되는 것, 오류 응답의 본문은 서버를 띄워야
 * 실제와 같게 확인할 수 있다.
 *
 * <p>서버가 다른 스레드에서 돌기 때문에 테스트의 트랜잭션을 되돌리는 방법을 쓸 수 없다. 넣은 회원과 세션은
 * 테스트가 끝날 때 직접 지운다. 회원은 이메일이 {@code @auth-test.example}로 끝나는 것만 만들고 지운다.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class AuthApiTest {

    /** 대문자를 섞어 둔다. 저장된 표기와 다른 대소문자로 로그인되는지 확인하는 데 쓴다. */
    private static final String ADMIN_EMAIL = "Admin@auth-test.example";

    private static final String MEMBER_EMAIL = "member@auth-test.example";
    private static final String PASSWORD = "correct-password";

    /**
     * htpasswd로 만든 해시와 그 비밀번호. README의 관리자 계정 만들기가 이 도구를 쓴다.
     * 테스트에만 쓰는 값이라 저장소에 있어도 된다.
     */
    private static final String HTPASSWD_HASH = "$2y$10$8FXlJA5S/8iD.B6VQ20wEeVB5DkH.4W6vWUtSlkIakiFNwEsrmDOK";

    private static final String HTPASSWD_PASSWORD = "htpasswd-test-password";

    @Value("${local.server.port}")
    int port;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    PasswordEncoder passwordEncoder;

    /** 진짜 조회를 그대로 쓴다. 조회가 실패하는 상황을 만들 때만 테스트가 끼어든다. */
    @MockitoSpyBean
    MemberRepository memberRepository;

    @BeforeEach
    void setUp() {
        cleanUp();
        insertMember(ADMIN_EMAIL, passwordEncoder.encode(PASSWORD), true);
        insertMember(MEMBER_EMAIL, passwordEncoder.encode(PASSWORD), false);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from member where email like '%@auth-test.example'");
        jdbcTemplate.update("delete from spring_session");
    }

    // ---------- 로그인 ----------

    @Test
    void 로그인하면_세션_쿠키를_받고_이메일과_관리자_여부가_내려온다() throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> response = browser.login(ADMIN_EMAIL, PASSWORD);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).containsEntry("email", ADMIN_EMAIL).containsEntry("admin", true);
        assertThat(browser.cookies).containsKey("SESSION");
    }

    @Test
    void 로그인한_쿠키로_me를_부르면_이메일과_관리자_여부가_내려온다() throws Exception {
        Browser browser = new Browser();
        browser.login(ADMIN_EMAIL, PASSWORD);

        HttpResponse<String> response = browser.get("/api/auth/me");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).containsOnlyKeys("email", "admin");
        assertThat(json(response)).containsEntry("email", ADMIN_EMAIL).containsEntry("admin", true);
    }

    @Test
    void 관리자가_아닌_회원은_admin이_false다() throws Exception {
        Browser browser = new Browser();
        browser.login(MEMBER_EMAIL, PASSWORD);

        assertThat(json(browser.get("/api/auth/me")))
                .containsEntry("email", MEMBER_EMAIL)
                .containsEntry("admin", false);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "admin@auth-test.example",
                "ADMIN@AUTH-TEST.EXAMPLE",
                "  Admin@auth-test.example  ",
                "Admin@auth-test.example\n",
                "\tAdmin@auth-test.example\r\n"
            })
    void 이메일은_대소문자를_구분하지_않고_앞뒤_공백을_지운다(String email) throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> response = browser.login(email, PASSWORD);

        assertThat(response.statusCode()).isEqualTo(200);
        // 응답의 이메일은 입력한 표기가 아니라 저장된 표기다
        assertThat(json(response)).containsEntry("email", ADMIN_EMAIL);
    }

    @Test
    void 틀린_비밀번호로는_로그인할_수_없다() throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> response = browser.login(ADMIN_EMAIL, "wrong-password");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(browser.get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 비밀번호는_대소문자를_구분한다() throws Exception {
        assertThat(new Browser().login(ADMIN_EMAIL, PASSWORD.toUpperCase()).statusCode())
                .isEqualTo(401);
    }

    @Test
    void 틀린_이메일과_틀린_비밀번호의_응답이_같다() throws Exception {
        HttpResponse<String> wrongEmail = new Browser().login("nobody@auth-test.example", PASSWORD);
        HttpResponse<String> wrongPassword = new Browser().login(ADMIN_EMAIL, "wrong-password");

        // 응답만 보고는 그 이메일의 계정이 있는지 알 수 없어야 한다
        assertThat(wrongEmail.statusCode()).isEqualTo(401);
        assertThat(wrongPassword.statusCode()).isEqualTo(401);
        assertThat(withoutTimestamp(wrongEmail)).isEqualTo(withoutTimestamp(wrongPassword));
        assertThat(headerNames(wrongEmail)).isEqualTo(headerNames(wrongPassword));
    }

    @Test
    void 아주_긴_비밀번호도_오류가_아니라_로그인_실패다() throws Exception {
        // bcrypt는 비밀번호의 앞 72바이트만 본다
        assertThat(new Browser().login(ADMIN_EMAIL, "x".repeat(500)).statusCode())
                .isEqualTo(401);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"email\":\"admin@auth-test.example\"}",
                "{\"password\":\"correct-password\"}",
                "{\"email\":\" \",\"password\":\"correct-password\"}",
                "{\"email\":\"admin@auth-test.example\",\"password\":\"\"}",
                "{\"email\":\"admin\\u0000@auth-test.example\",\"password\":\"correct-password\"}",
                "{\"email\":\"admin\\n@auth-test.example\",\"password\":\"correct-password\"}",
                "{\"email\":\"admin@auth-test.example\\u0000\",\"password\":\"correct-password\"}",
                "이건 JSON이 아니다"
            })
    void 이메일이나_비밀번호가_빠진_로그인_요청은_400이다(String body) throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();

        assertThat(browser.post("/api/auth/login", body).statusCode()).isEqualTo(400);
    }

    @Test
    void 회원을_찾다가_서버_쪽_오류가_나면_로그인_실패가_아니라_500이고_기록에_남는다(CapturedOutput output) throws Exception {
        doThrow(new DataAccessResourceFailureException("테스트가 일부러 낸 조회 오류"))
                .when(memberRepository)
                .findByEmail(anyString());
        Browser browser = new Browser();

        HttpResponse<String> response = browser.login(ADMIN_EMAIL, PASSWORD);

        // 맞는 비밀번호를 넣었는데 "이메일 또는 비밀번호가 올바르지 않다"로 보이면 원인을 찾을 수 없다
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(json(response)).containsOnlyKeys("timestamp", "status", "error", "path");
        assertThat(output).contains("테스트가 일부러 낸 조회 오류");
        assertThat(browser.get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void htpasswd로_만든_해시로_로그인된다() throws Exception {
        insertMember("htpasswd@auth-test.example", "{bcrypt}" + HTPASSWD_HASH, true);

        assertThat(new Browser().login("htpasswd@auth-test.example", HTPASSWD_PASSWORD).statusCode())
                .isEqualTo(200);
    }

    @Test
    void 해시_앞의_방법_이름이_빠져_있어도_로그인된다() throws Exception {
        insertMember("no-prefix@auth-test.example", HTPASSWD_HASH, true);

        assertThat(new Browser().login("no-prefix@auth-test.example", HTPASSWD_PASSWORD).statusCode())
                .isEqualTo(200);
    }

    // ---------- 세션 ----------

    @Test
    void 세션은_DB에_저장되고_14일_동안_요청이_없으면_끝난다() throws Exception {
        new Browser().login(ADMIN_EMAIL, PASSWORD);

        // 세션이 서버의 메모리가 아니라 DB에 있어서, 서버를 다시 띄워도 로그인이 유지된다
        Integer maxInactiveSeconds = jdbcTemplate.queryForObject(
                "select max_inactive_interval from spring_session where principal_name = ?",
                Integer.class,
                ADMIN_EMAIL);
        assertThat(maxInactiveSeconds).isEqualTo(14 * 24 * 60 * 60);
    }

    @Test
    void 세션_쿠키는_자바스크립트에서_읽을_수_없고_HTTPS에서만_보낸다() throws Exception {
        Browser browser = new Browser();
        browser.login(ADMIN_EMAIL, PASSWORD);

        assertThat(browser.sessionSetCookie)
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Lax")
                .contains("Path=/")
                // 400일. 브라우저를 닫아도 쿠키가 남는다
                .contains("Max-Age=34560000");
    }

    @Test
    void 비밀번호를_바꿔도_세션은_남고_README의_명령으로_지우면_전에_받은_쿠키로_들어올_수_없다() throws Exception {
        Browser admin = new Browser();
        admin.login(ADMIN_EMAIL, PASSWORD);
        Browser member = new Browser();
        member.login(MEMBER_EMAIL, PASSWORD);

        jdbcTemplate.update(
                "update member set password_hash = ? where lower(email) = lower(?)",
                passwordEncoder.encode("new-password"),
                ADMIN_EMAIL);
        // 세션은 로그인하던 순간의 정보를 담고 있어서, 비밀번호만 바꿔서는 끝나지 않는다
        assertThat(admin.get("/api/auth/me").statusCode()).isEqualTo(200);

        // README의 명령. 이메일의 대소문자가 저장된 표기와 달라도 지워진다
        jdbcTemplate.update(
                "delete from spring_session where lower(principal_name) = lower(?)", ADMIN_EMAIL.toUpperCase());

        assertThat(admin.get("/api/auth/me").statusCode()).isEqualTo(401);
        // 다른 회원의 세션은 그대로다
        assertThat(member.get("/api/auth/me").statusCode()).isEqualTo(200);
        // 세션에 담겨 있던 값도 함께 지워진다. 남은 것은 다른 회원의 세션에 딸린 것뿐이다
        assertThat(jdbcTemplate.queryForObject(
                        "select count(distinct session_primary_id) from spring_session_attributes", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void 로그인하면_세션_번호가_바뀐다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();
        String before = browser.cookies.get("SESSION");

        browser.login(ADMIN_EMAIL, PASSWORD);

        // 로그인 전의 번호를 알고 있던 사람이 로그인된 세션을 쓸 수 없어야 한다
        assertThat(browser.cookies.get("SESSION")).isNotEqualTo(before);
        Browser attacker = new Browser();
        attacker.cookies.put("SESSION", before);
        assertThat(attacker.get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 같은_세션으로_로그인을_동시에_보내도_둘_다_로그인된다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();

        // 로그인 버튼을 빠르게 두 번 누른 경우다.
        List<HttpResponse<String>> responses =
                browser.postAtOnce("/api/auth/login", loginBody(ADMIN_EMAIL, PASSWORD), 2);

        assertThat(responses).extracting(HttpResponse::statusCode).containsOnly(200);
        // 브라우저에는 두 응답 가운데 하나의 쿠키만 남는다. 어느 쪽이 남아도 로그인된 상태여야 한다.
        for (HttpResponse<String> response : responses) {
            Browser after = new Browser();
            after.rememberCookies(response);
            assertThat(after.get("/api/auth/me").statusCode()).isEqualTo(200);
        }
    }

    // ---------- 로그아웃 ----------

    @Test
    void 로그아웃하면_같은_쿠키로_me를_불러도_401이다() throws Exception {
        Browser browser = new Browser();
        browser.login(ADMIN_EMAIL, PASSWORD);
        Browser copied = new Browser();
        copied.cookies.putAll(browser.cookies);

        HttpResponse<String> response = browser.logout();

        assertThat(response.statusCode()).isEqualTo(204);
        // 브라우저가 쿠키를 지우지 않고 그대로 보내도 들어올 수 없다
        assertThat(copied.get("/api/auth/me").statusCode()).isEqualTo(401);
        assertThat(sessionCount(ADMIN_EMAIL)).isZero();
    }

    @Test
    void 로그인하지_않고_로그아웃해도_204다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();

        assertThat(browser.post("/api/auth/logout", "").statusCode()).isEqualTo(204);
    }

    // ---------- 권한 ----------

    @Test
    void 로그인하지_않고_me를_부르면_401이다() throws Exception {
        assertThat(new Browser().get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 로그인하지_않고_관리자_주소를_부르면_401이다() throws Exception {
        assertThat(new Browser().get("/api/admin/posts").statusCode()).isEqualTo(401);
    }

    @Test
    void 관리자가_아닌_회원이_관리자_주소를_부르면_403이다() throws Exception {
        Browser browser = new Browser();
        browser.login(MEMBER_EMAIL, PASSWORD);

        assertThat(browser.get("/api/admin/posts").statusCode()).isEqualTo(403);
    }

    @Test
    void 관리자는_관리자_주소를_부를_수_있다() throws Exception {
        Browser browser = new Browser();
        browser.login(ADMIN_EMAIL, PASSWORD);

        // 관리자 API는 아직 없다. 권한 검사를 통과해서 "그런 주소가 없다"까지 간 것을 확인한다.
        assertThat(browser.get("/api/admin/posts").statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/posts", "/api/tags", "/api/ping", "/actuator/health"})
    void 독자용_API는_로그인_없이_부를_수_있고_세션을_만들지_않는다(String path) throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> response = browser.get(path);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(jdbcTemplate.queryForObject("select count(*) from spring_session", Integer.class))
                .isZero();
    }

    @Test
    void 없는_글의_주소는_로그인을_요구하지_않고_404다() throws Exception {
        assertThat(new Browser().get("/api/posts/no-such-post").statusCode()).isEqualTo(404);
    }

    @Test
    void 로그인에_실패한_요청은_세션을_만들지_않는다() throws Exception {
        assertThat(new Browser().get("/api/auth/me").statusCode()).isEqualTo(401);
        assertThat(new Browser().get("/api/admin/posts").statusCode()).isEqualTo(401);

        assertThat(jdbcTemplate.queryForObject("select count(*) from spring_session", Integer.class))
                .isZero();
    }

    // ---------- CSRF ----------

    @Test
    void CSRF_토큰은_헤더_이름과_함께_내려온다() throws Exception {
        HttpResponse<String> response = new Browser().get("/api/auth/csrf");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).containsOnlyKeys("headerName", "token");
        assertThat(json(response)).containsEntry("headerName", "X-CSRF-TOKEN");
        assertThat((String) json(response).get("token")).isNotBlank();
    }

    @Test
    void CSRF_토큰_없이_로그인하면_403이다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();
        browser.csrfToken = null;

        HttpResponse<String> response = browser.post("/api/auth/login", loginBody(ADMIN_EMAIL, PASSWORD));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(browser.get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 틀린_CSRF_토큰으로_로그인하면_403이다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();
        browser.csrfToken = "wrong-token";

        assertThat(browser.post("/api/auth/login", loginBody(ADMIN_EMAIL, PASSWORD)).statusCode())
                .isEqualTo(403);
    }

    @Test
    void 다른_세션에서_받은_CSRF_토큰은_쓸_수_없다() throws Exception {
        Browser other = new Browser();
        other.fetchCsrfToken();
        Browser browser = new Browser();
        browser.fetchCsrfToken();
        browser.csrfToken = other.csrfToken;

        assertThat(browser.post("/api/auth/login", loginBody(ADMIN_EMAIL, PASSWORD)).statusCode())
                .isEqualTo(403);
    }

    @Test
    void CSRF_토큰_없이_로그아웃하면_403이고_로그인이_유지된다() throws Exception {
        Browser browser = new Browser();
        browser.login(ADMIN_EMAIL, PASSWORD);
        browser.csrfToken = null;

        assertThat(browser.post("/api/auth/logout", "").statusCode()).isEqualTo(403);
        assertThat(browser.get("/api/auth/me").statusCode()).isEqualTo(200);
    }

    @Test
    void 로그인_전에_받은_CSRF_토큰은_로그인_뒤에_쓸_수_없다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();
        String tokenBeforeLogin = browser.csrfToken;
        browser.post("/api/auth/login", loginBody(ADMIN_EMAIL, PASSWORD));

        browser.csrfToken = tokenBeforeLogin;
        assertThat(browser.post("/api/auth/logout", "").statusCode()).isEqualTo(403);

        // 다시 받은 토큰으로는 된다
        browser.fetchCsrfToken();
        assertThat(browser.post("/api/auth/logout", "").statusCode()).isEqualTo(204);
    }

    @Test
    void 로그인_직후_CSRF_토큰을_동시에_받아도_모두_쓸_수_있다() throws Exception {
        Browser browser = new Browser();
        browser.fetchCsrfToken();
        browser.post("/api/auth/login", loginBody(ADMIN_EMAIL, PASSWORD));

        // 화면의 여러 곳이 동시에 토큰을 받는 경우다.
        List<HttpResponse<String>> responses = browser.getAtOnce("/api/auth/csrf", 4);

        assertThat(responses).extracting(HttpResponse::statusCode).containsOnly(200);
        for (HttpResponse<String> response : responses) {
            browser.csrfToken = (String) json(response).get("token");
            // CSRF 검사를 통과한다. 관리자 API가 아직 없어서 404다.
            assertThat(browser.post("/api/admin/posts", "{}").statusCode()).isEqualTo(404);
        }
    }

    @Test
    void 관리자여도_CSRF_토큰_없이_내용을_바꾸는_요청은_403이다() throws Exception {
        Browser browser = new Browser();
        browser.login(ADMIN_EMAIL, PASSWORD);
        browser.csrfToken = null;

        assertThat(browser.post("/api/admin/posts", "{}").statusCode()).isEqualTo(403);

        // 토큰이 있으면 CSRF 검사를 통과한다. 관리자 API가 아직 없어서 404다.
        browser.fetchCsrfToken();
        assertThat(browser.post("/api/admin/posts", "{}").statusCode()).isEqualTo(404);
    }

    // ---------- 오류 응답 ----------

    @Test
    void 오류_응답의_본문은_모두_같은_모양이다() throws Exception {
        Browser member = new Browser();
        member.login(MEMBER_EMAIL, PASSWORD);
        Browser withToken = new Browser();
        withToken.fetchCsrfToken();

        List<HttpResponse<String>> errors = List.of(
                withToken.post("/api/auth/login", "{}"), // 400
                new Browser().get("/api/auth/me"), // 401: 로그인하지 않음
                withToken.post("/api/auth/login", loginBody(ADMIN_EMAIL, "wrong-password")), // 401: 로그인 실패
                member.get("/api/admin/posts"), // 403: 관리자가 아님
                new Browser().post("/api/auth/logout", ""), // 403: CSRF 토큰 없음
                new Browser().get("/api/posts/no-such-post")); // 404

        assertThat(errors).extracting(HttpResponse::statusCode).containsExactly(400, 401, 401, 403, 403, 404);
        for (HttpResponse<String> error : errors) {
            assertThat(json(error)).containsOnlyKeys("timestamp", "status", "error", "path");
            assertThat(json(error)).containsEntry("status", error.statusCode());
        }
    }

    // ---------- 도우미 ----------

    private void insertMember(String email, String passwordHash, boolean admin) {
        jdbcTemplate.update(
                "insert into member (email, password_hash, is_admin) values (?, ?, ?)", email, passwordHash, admin);
    }

    private int sessionCount(String email) {
        return jdbcTemplate.queryForObject(
                "select count(*) from spring_session where principal_name = ?", Integer.class, email);
    }

    private static String loginBody(String email, String password) {
        return "{\"email\":\"" + jsonEscaped(email) + "\",\"password\":\"" + password + "\"}";
    }

    /** 탭과 줄바꿈을 JSON 문자열 안에 쓸 수 있는 표기로 바꾼다. 그대로 넣으면 JSON이 아니게 된다. */
    private static String jsonEscaped(String value) {
        return value.replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static Map<String, Object> json(HttpResponse<String> response) {
        return JsonParserFactory.getJsonParser().parseMap(response.body());
    }

    /** 오류 응답의 본문에서 요청마다 달라지는 시각만 뺀다. */
    private static Map<String, Object> withoutTimestamp(HttpResponse<String> response) {
        Map<String, Object> body = new LinkedHashMap<>(json(response));
        assertThat(body.remove("timestamp")).isNotNull();
        return body;
    }

    private static List<String> headerNames(HttpResponse<String> response) {
        return response.headers().map().keySet().stream().sorted().toList();
    }

    /**
     * 브라우저 흉내. 받은 쿠키를 기억했다가 다음 요청에 보내고, CSRF 토큰을 헤더에 넣는다.
     *
     * <p>자바의 HttpClient에 쿠키를 맡기지 않고 직접 다룬다. 세션 쿠키는 HTTPS에서만 보내는 쿠키인데 테스트는
     * HTTP로 부르기 때문에, 맡기면 쿠키를 보내지 않는다.
     */
    private final class Browser {

        private final HttpClient http = HttpClient.newHttpClient();
        final Map<String, String> cookies = new LinkedHashMap<>();
        String csrfHeaderName;
        String csrfToken;

        /** 가장 최근에 받은 세션 쿠키의 Set-Cookie 헤더 원문. */
        String sessionSetCookie;

        /** 프론트엔드가 하는 순서대로 로그인한다: CSRF 토큰 받기, 로그인, 토큰 다시 받기. */
        HttpResponse<String> login(String email, String password) throws Exception {
            fetchCsrfToken();
            HttpResponse<String> response = post("/api/auth/login", loginBody(email, password));
            if (response.statusCode() == 200) {
                fetchCsrfToken();
            }
            return response;
        }

        HttpResponse<String> logout() throws Exception {
            return post("/api/auth/logout", "");
        }

        void fetchCsrfToken() throws Exception {
            Map<String, Object> body = json(get("/api/auth/csrf"));
            csrfHeaderName = (String) body.get("headerName");
            csrfToken = (String) body.get("token");
        }

        HttpResponse<String> get(String path) throws Exception {
            return send(request(path).GET());
        }

        HttpResponse<String> post(String path, String body) throws Exception {
            return send(postRequest(path, body));
        }

        /** 같은 쿠키로 같은 요청을 동시에 보낸다. 응답의 쿠키는 기억하지 않는다. */
        List<HttpResponse<String>> getAtOnce(String path, int count) throws Exception {
            return sendAtOnce(request(path).GET().build(), count);
        }

        /** 같은 쿠키와 같은 CSRF 토큰으로 같은 요청을 동시에 보낸다. 응답의 쿠키는 기억하지 않는다. */
        List<HttpResponse<String>> postAtOnce(String path, String body, int count) throws Exception {
            return sendAtOnce(postRequest(path, body).build(), count);
        }

        private List<HttpResponse<String>> sendAtOnce(HttpRequest request, int count) throws Exception {
            List<CompletableFuture<HttpResponse<String>>> sending = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                sending.add(http.sendAsync(request, HttpResponse.BodyHandlers.ofString()));
            }
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (CompletableFuture<HttpResponse<String>> each : sending) {
                responses.add(each.get());
            }
            return responses;
        }

        private HttpRequest.Builder postRequest(String path, String body) {
            HttpRequest.Builder request = request(path)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (csrfToken != null) {
                request.header(csrfHeaderName, csrfToken);
            }
            return request;
        }

        private HttpRequest.Builder request(String path) {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
            if (!cookies.isEmpty()) {
                request.header(
                        "Cookie",
                        cookies.entrySet().stream()
                                .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                                .collect(Collectors.joining("; ")));
            }
            return request;
        }

        private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            rememberCookies(response);
            return response;
        }

        /** 응답이 내려준 쿠키를 기억한다. */
        void rememberCookies(HttpResponse<String> response) {
            for (String setCookie : response.headers().allValues("Set-Cookie")) {
                String[] nameAndValue = setCookie.split(";", 2)[0].split("=", 2);
                if (nameAndValue[1].isEmpty() || setCookie.contains("Max-Age=0")) {
                    cookies.remove(nameAndValue[0]);
                } else {
                    cookies.put(nameAndValue[0], nameAndValue[1]);
                }
                if (nameAndValue[0].equals("SESSION")) {
                    sessionSetCookie = setCookie;
                }
            }
        }
    }
}
