package my.konglog.image;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 이미지 업로드 설정값.
 *
 * @param baseUrl 이미지 주소의 앞부분. 끝의 {@code /}는 지운다. 비어 있으면 {@value #DEFAULT_BASE_URL}이다
 * @param localDir 이미지를 S3 대신 저장할 폴더. 로컬 개발용이고 {@code ./gradlew bootRun}만 넣는다. S3 설정값이 다 있으면
 *     쓰지 않는다
 * @param s3 이미지를 올릴 S3
 */
@ConfigurationProperties("konglog.image")
public record ImageProperties(String baseUrl, String localDir, S3 s3) {

    static final String DEFAULT_BASE_URL = "https://images.konglog.my";

    public ImageProperties {
        baseUrl = strip(baseUrl).replaceAll("/+$", "");
        if (baseUrl.isEmpty()) {
            baseUrl = DEFAULT_BASE_URL;
        }
        localDir = strip(localDir);
        s3 = s3 == null ? new S3(null, null, null, null, null) : s3;
    }

    /**
     * 이미지를 올릴 S3의 설정값.
     *
     * @param bucket 버킷(S3에서 파일을 담는 곳)의 이름
     * @param region 버킷이 있는 AWS 지역. 예: {@code ap-northeast-2}
     * @param accessKey 접속 키의 아이디
     * @param secretKey 접속 키의 비밀값
     * @param endpoint S3의 주소. 비어 있으면 진짜 S3다. 테스트가 가짜 S3로 보낼 때만 넣는다
     */
    public record S3(String bucket, String region, String accessKey, String secretKey, String endpoint) {

        public S3 {
            bucket = strip(bucket);
            region = strip(region);
            accessKey = strip(accessKey);
            secretKey = strip(secretKey);
            endpoint = strip(endpoint);
        }

        /** 올리는 데 필요한 네 값이 모두 있는지. */
        boolean usable() {
            return missing().isEmpty();
        }

        /** 비어 있는 값의 환경 변수 이름들. */
        List<String> missing() {
            List<String> missing = new ArrayList<>();
            if (bucket.isEmpty()) {
                missing.add("IMAGE_S3_BUCKET");
            }
            if (region.isEmpty()) {
                missing.add("IMAGE_S3_REGION");
            }
            if (accessKey.isEmpty()) {
                missing.add("IMAGE_S3_ACCESS_KEY");
            }
            if (secretKey.isEmpty()) {
                missing.add("IMAGE_S3_SECRET_KEY");
            }
            return missing;
        }

        /** 접속 키가 로그에 나오지 않게 한다. record가 저절로 만드는 글자에는 모든 값이 들어간다. */
        @Override
        public String toString() {
            return "S3[missing=" + missing() + "]";
        }
    }

    private static String strip(String value) {
        return value == null ? "" : value.strip();
    }
}
