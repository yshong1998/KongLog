package my.konglog.image;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * 이미지의 크기 제한과, 로컬 폴더에 저장한 이미지를 보는 것을 확인한다.
 *
 * <p>실제 포트로 서버를 띄우고 HTTP로 부른다. 크기 제한은 톰캣(요청을 받는 서버)이 파일을 읽으면서 걸어서, 서버 없이
 * 부르는 MockMvc로는 확인할 수 없다.
 */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "konglog.draft-api.token=" + ImageUploadApiTest.TOKEN)
class ImageSizeLimitTest {

    private static final int LIMIT = 10 * 1024 * 1024;

    private static final String BOUNDARY = "image-test-boundary";

    @TempDir
    static Path directory;

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void localDirectory(DynamicPropertyRegistry registry) {
        registry.add("konglog.image.local-dir", () -> directory.resolve("images").toString());
        registry.add("konglog.image.base-url", () -> "http://localhost/local-images");
    }

    @Test
    void 꼭_10MB인_이미지는_받고_폴더에_저장해_보여_준다() throws Exception {
        byte[] image = pngOfSize(LIMIT);

        HttpResponse<String> response = upload(image, ImageUploadApiTest.TOKEN);

        assertThat(response.statusCode()).isEqualTo(201);
        String url = JsonPath.read(response.body(), "$.url");
        HttpResponse<byte[]> saved = send(
                HttpRequest.newBuilder(uri(URI.create(url).getPath())).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(saved.headers().firstValue("Content-Type")).hasValue("image/png");
        assertThat(saved.body()).isEqualTo(image);
    }

    @ParameterizedTest
    @ValueSource(
            ints = {
                // 1바이트 초과
                LIMIT + 1,
                // 요청 전체의 최대 크기(11MB)도 넘음
                12 * 1024 * 1024,
                // 휴대폰의 큰 사진
                40 * 1024 * 1024
            })
    void 크기가_10MB를_넘으면_413이고_이유를_알_수_있다(int size) throws Exception {
        long before = savedCount();

        HttpResponse<String> response = upload(pngOfSize(size), ImageUploadApiTest.TOKEN);

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo("IMAGE_TOO_LARGE");
        assertThat(savedCount()).isEqualTo(before);
    }

    @Test
    void 토큰이_틀리면_큰_파일이어도_401이다() throws Exception {
        HttpResponse<String> response = upload(pngOfSize(40 * 1024 * 1024), "wrong");

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void 파일을_보내는_형식이_깨져_있으면_400이다() throws Exception {
        // 구분선을 적지 않았다
        HttpRequest request = HttpRequest.newBuilder(uri("/api/drafts/images"))
                .header("Authorization", "Bearer " + ImageUploadApiTest.TOKEN)
                .header("Content-Type", "multipart/form-data")
                .POST(HttpRequest.BodyPublishers.ofByteArray(TestImages.png()))
                .build();

        HttpResponse<String> response = send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo("INVALID_INPUT");
    }

    /** 크기가 꼭 size인 PNG. 그림 데이터 조각을 하나 더 넣어 크기를 맞춘다. 화면에 그려지는 파일은 아니다. */
    private static byte[] pngOfSize(int size) {
        byte[] png = TestImages.png();
        int endChunk = 12;
        byte[] filler = TestImages.pngChunk("IDAT", new byte[size - png.length - 12]);
        return TestImages.join(
                Arrays.copyOf(png, png.length - endChunk),
                filler,
                Arrays.copyOfRange(png, png.length - endChunk, png.length));
    }

    private HttpResponse<String> upload(byte[] image, String token) throws Exception {
        byte[] body = TestImages.join(
                TestImages.ascii("--" + BOUNDARY + "\r\n"
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"photo.png\"\r\n"
                        + "Content-Type: image/png\r\n\r\n"),
                image,
                TestImages.ascii("\r\n--" + BOUNDARY + "--\r\n"));
        HttpRequest request = HttpRequest.newBuilder(uri("/api/drafts/images"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        return send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler)
            throws Exception {
        try (HttpClient client =
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            return client.send(request, handler);
        }
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static long savedCount() throws IOException {
        Path images = directory.resolve("images");
        if (!Files.exists(images)) {
            return 0;
        }
        try (Stream<Path> files = Files.list(images)) {
            return files.count();
        }
    }
}
