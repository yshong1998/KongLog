package my.konglog.image;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

/**
 * 이미지를 어디에 둘지 정한다.
 *
 * <ol>
 *   <li>S3 설정값이 다 있으면 S3에 올린다.
 *   <li>없고 로컬 폴더가 정해져 있으면 그 폴더에 저장한다. {@code ./gradlew bootRun}이 이 상태다.
 *   <li>둘 다 없으면 업로드를 503으로 거절한다. 앱은 뜨고 다른 API는 그대로 동작한다.
 * </ol>
 */
@Configuration
@EnableConfigurationProperties(ImageProperties.class)
public class ImageStorageConfig {

    private static final Logger log = LoggerFactory.getLogger(ImageStorageConfig.class);

    @Bean
    ImageStorage imageStorage(ImageProperties properties) {
        ImageProperties.S3 s3 = properties.s3();
        if (s3.usable()) {
            return new S3ImageStorage(s3Client(s3), s3.bucket());
        }
        if (!properties.localDir().isEmpty()) {
            log.info("이미지를 S3 대신 폴더에 저장한다: {}", properties.localDir());
            return new LocalImageStorage(Path.of(properties.localDir()));
        }
        log.warn("이미지용 S3 설정값이 없다: {}. 이미지 업로드를 503으로 거절한다.", s3.missing());
        return (name, type, data) -> {
            throw ImageApiException.storageNotConfigured();
        };
    }

    private static S3Client s3Client(ImageProperties.S3 s3) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(s3.region()))
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create(s3.accessKey(), s3.secretKey())))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(5))
                        .socketTimeout(Duration.ofSeconds(20)))
                // 실패하면 SDK가 몇 번 더 해 본다. 다시 한 것까지 합쳐 이 시간을 넘기지 않는다.
                .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(40)));
        if (!s3.endpoint().isEmpty()) {
            builder.endpointOverride(URI.create(s3.endpoint())).forcePathStyle(true);
        }
        return builder.build();
    }
}
