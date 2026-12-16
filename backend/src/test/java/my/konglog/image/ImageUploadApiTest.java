package my.konglog.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 이미지 업로드 API를 확인한다. 관리자용(/api/admin/images)과 초안 API용(/api/drafts/images) 둘 다다.
 *
 * <p>S3 설정값이 있을 때다. 진짜 S3가 아니라 {@link FakeS3}로 보내고, 거기에 무엇이 도착했는지까지 본다. 크기 제한은
 * 실제 포트로 띄워야 동작해서 {@link ImageSizeLimitTest}가 확인한다.
 */
@SpringBootTest(
        properties = {
            "konglog.draft-api.token=" + ImageUploadApiTest.TOKEN,
            "konglog.image.base-url=https://images.example.com/",
            "konglog.image.s3.bucket=test-bucket",
            "konglog.image.s3.region=ap-northeast-2",
            "konglog.image.s3.access-key=test-access-key",
            "konglog.image.s3.secret-key=test-secret-key"
        })
class ImageUploadApiTest {

    /** 테스트에만 쓰는 토큰이라 저장소에 있어도 된다. */
    static final String TOKEN = "image-api-test-token-0123456789-abcdefghij";

    private static final String ADMIN = "/api/admin/images";

    private static final String DRAFT = "/api/drafts/images";

    private static final FakeS3 S3 = new FakeS3();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @DynamicPropertySource
    static void s3(DynamicPropertyRegistry registry) {
        registry.add("konglog.image.s3.endpoint", S3::endpoint);
    }

    @AfterAll
    static void stop() {
        S3.close();
    }

    @BeforeEach
    void setUp() {
        S3.reset();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ---------- 올리기 ----------

    @ParameterizedTest
    @CsvSource({
        "PNG, png, image/png",
        "JPEG, jpg, image/jpeg",
        "WEBP, webp, image/webp",
        "GIF, gif, image/gif"
    })
    void 관리자가_올리면_S3에_저장하고_이미지_주소를_내려준다(ImageType type, String extension, String contentType)
            throws Exception {
        byte[] image = image(type);

        String url = urlOf(asAdmin(multipart(ADMIN).file(file("photo." + extension, image)))
                .andExpect(status().isCreated()));

        assertThat(url).matches("https://images\\.example\\.com/[0-9a-f-]{36}\\." + extension);
        assertThat(S3.received()).hasSize(1);
        FakeS3.Received request = S3.received().getFirst();
        assertThat(request.method()).isEqualTo("PUT");
        // 주소의 파일 이름과 S3에 저장한 이름이 같다
        assertThat(request.path())
                .isEqualTo("/test-bucket/" + url.substring("https://images.example.com/".length()));
        assertThat(request.headers().getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo(contentType);
        assertThat(request.headers().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo(S3ImageStorage.CACHE_CONTROL);
        assertThat(request.body()).isEqualTo(image);
    }

    @Test
    void 초안_API의_토큰으로_올린다() throws Exception {
        String url = urlOf(withToken(multipart(DRAFT).file(file("photo.png", TestImages.png())))
                .andExpect(status().isCreated()));

        assertThat(url).startsWith("https://images.example.com/").endsWith(".png");
        assertThat(S3.received()).hasSize(1);
    }

    @Test
    void 같은_이미지를_두_번_올리면_주소가_다르다() throws Exception {
        String first = urlOf(asAdmin(multipart(ADMIN).file(file("photo.png", TestImages.png()))));
        String second = urlOf(asAdmin(multipart(ADMIN).file(file("photo.png", TestImages.png()))));

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void 올린_파일의_이름은_주소에_쓰지_않는다() throws Exception {
        String url = urlOf(asAdmin(multipart(ADMIN).file(file("../../홍길동 여권.png", TestImages.png())))
                .andExpect(status().isCreated()));

        assertThat(url).matches("https://images\\.example\\.com/[0-9a-f-]{36}\\.png");
    }

    @Test
    void 이름과_보낸_종류가_틀려도_내용대로_저장한다() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "photo.txt", "text/plain", TestImages.png());

        String url = urlOf(asAdmin(multipart(ADMIN).file(file)).andExpect(status().isCreated()));

        assertThat(url).endsWith(".png");
        assertThat(S3.received().getFirst().headers().getFirst(HttpHeaders.CONTENT_TYPE))
                .isEqualTo("image/png");
    }

    @ParameterizedTest
    @ValueSource(strings = {ADMIN, DRAFT})
    void 사진의_위치를_지우고_저장한다(String path) throws Exception {
        MockMultipartHttpServletRequestBuilder request =
                multipart(path).file(file("photo.jpg", TestImages.jpegFromPhone(6)));
        (path.equals(ADMIN) ? asAdmin(request) : withToken(request)).andExpect(status().isCreated());

        assertThat(new String(S3.received().getFirst().body(), StandardCharsets.ISO_8859_1))
                .doesNotContain(TestImages.SECRET)
                .contains("JFIF");
    }

    // ---------- 권한 ----------

    @Test
    void 로그인하지_않으면_관리자용은_401이다() throws Exception {
        mockMvc.perform(multipart(ADMIN).file(file("photo.png", TestImages.png())).with(csrf()))
                .andExpect(status().isUnauthorized());

        assertThat(S3.received()).isEmpty();
    }

    @Test
    void 관리자가_아니면_관리자용은_403이다() throws Exception {
        mockMvc.perform(multipart(ADMIN)
                        .file(file("photo.png", TestImages.png()))
                        .with(user("reader@image-test.example").roles("USER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        assertThat(S3.received()).isEmpty();
    }

    @Test
    void CSRF_토큰이_없으면_관리자용은_403이다() throws Exception {
        mockMvc.perform(multipart(ADMIN)
                        .file(file("photo.png", TestImages.png()))
                        .with(user("admin@image-test.example").roles("ADMIN")))
                .andExpect(status().isForbidden());

        assertThat(S3.received()).isEmpty();
    }

    @Test
    void 초안_API의_토큰으로_관리자용은_부를_수_없다() throws Exception {
        mockMvc.perform(multipart(ADMIN)
                        .file(file("photo.png", TestImages.png()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .with(csrf()))
                .andExpect(status().isUnauthorized());

        assertThat(S3.received()).isEmpty();
    }

    @Test
    void 토큰이_없거나_틀리면_초안_API용은_401이다() throws Exception {
        mockMvc.perform(multipart(DRAFT).file(file("photo.png", TestImages.png())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(DRAFT)
                        .file(file("photo.png", TestImages.png()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN + "x"))
                .andExpect(status().isUnauthorized());

        assertThat(S3.received()).isEmpty();
    }

    // ---------- 받지 않는 파일 ----------

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>",
                "<html><script>alert(1)</script></html>",
                "%PDF-1.7",
                "BM bitmap",
                "그냥 글자",
                "x"
            })
    void 이름만_이미지인_파일은_400이다(String content) throws Exception {
        asAdmin(multipart(ADMIN).file(file("photo.png", content.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMAGE_TYPE_NOT_ALLOWED"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.path").value(ADMIN))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").exists());

        assertThat(S3.received()).isEmpty();
    }

    @Test
    void 앞부분만_이미지인_파일은_400이다() throws Exception {
        byte[] fake = TestImages.join(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, TestImages.ascii("<html>"));

        withToken(multipart(DRAFT).file(file("photo.jpg", fake)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMAGE_TYPE_NOT_ALLOWED"));

        assertThat(S3.received()).isEmpty();
    }

    @Test
    void 파일이_없거나_비어_있으면_400이다() throws Exception {
        asAdmin(multipart(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        asAdmin(multipart(ADMIN).file(file("photo.png", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        // 칸의 이름이 다르다
        asAdmin(multipart(ADMIN).file(new MockMultipartFile("image", TestImages.png())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void 파일을_보내는_형식이_아니면_415다() throws Exception {
        mockMvc.perform(post(DRAFT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"file\":\"photo.png\"}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    // ---------- S3 오류 ----------

    @ParameterizedTest
    @ValueSource(ints = {403, 404, 500})
    void S3가_거절하면_502이다(int s3Status) throws Exception {
        S3.respondWith(s3Status);

        asAdmin(multipart(ADMIN).file(file("photo.png", TestImages.png())))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_FAILED"));
    }

    // ---------- 도우미 ----------

    private ResultActions asAdmin(MockMultipartHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(
                request.with(user("admin@image-test.example").roles("ADMIN")).with(csrf()));
    }

    private ResultActions withToken(MockMultipartHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));
    }

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "image/png", content);
    }

    private static byte[] image(ImageType type) {
        return switch (type) {
            case PNG -> TestImages.png();
            case JPEG -> TestImages.jpeg();
            case WEBP -> TestImages.webp();
            case GIF -> TestImages.gif();
        };
    }

    private static String urlOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), "$.url");
    }
}
