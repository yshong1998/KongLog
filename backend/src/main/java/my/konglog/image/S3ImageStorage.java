package my.konglog.image;

import java.io.ByteArrayInputStream;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** 이미지를 S3에 올린다. 올리기만 한다. 읽거나 지우지 않으므로 접속 키에는 올리는 권한만 있으면 된다. */
@RequiredArgsConstructor
class S3ImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ImageStorage.class);

    /** 브라우저와 CloudFront가 1년 동안 다시 묻지 않고 쓴다. 이름을 매번 새로 지어서 같은 주소의 내용은 바뀌지 않는다. */
    static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Client s3;

    private final String bucket;

    @Override
    public void save(String name, ImageType type, byte[] data) {
        // RequestBody.fromBytes는 데이터를 한 벌 더 복사한다. 큰 이미지에서 메모리를 아끼려고 복사하지 않는 방법을 쓴다.
        RequestBody body = RequestBody.fromContentProvider(
                () -> new ByteArrayInputStream(data), data.length, type.getContentType());
        try {
            s3.putObject(
                    request -> request.bucket(bucket)
                            .key(name)
                            .contentType(type.getContentType())
                            .cacheControl(CACHE_CONTROL),
                    body);
        } catch (SdkException e) {
            log.error("이미지를 S3에 올리지 못했다.", e);
            throw ImageApiException.uploadFailed();
        }
    }
}
