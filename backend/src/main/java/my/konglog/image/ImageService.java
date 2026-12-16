package my.konglog.image;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import my.konglog.image.ImageMetadataCleaner.BrokenImageException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 이미지를 확인하고 저장한다. 관리자 화면과 초안 API가 함께 쓴다.
 *
 * <p>크기는 여기까지 오기 전에 확인한다. 10MB를 넘으면 Spring이 요청을 거절한다(application.yaml의
 * spring.servlet.multipart).
 */
@Service
@RequiredArgsConstructor
public class ImageService {

    private final ImageStorage imageStorage;

    private final ImageProperties properties;

    /**
     * 이미지 하나를 저장한다.
     *
     * @param file 올린 파일. 이름과, 보낸 쪽이 적은 종류는 쓰지 않는다
     * @return 본문에 넣을 이미지 주소
     */
    public ImageResponse upload(MultipartFile file) {
        if (file.isEmpty()) {
            throw ImageApiException.fileMissing();
        }
        byte[] data = read(file);
        ImageType type = ImageType.detect(data).orElseThrow(ImageApiException::typeNotAllowed);
        byte[] cleaned = clean(type, data);
        // 짐작할 수 없고 겹치지 않는 이름을 새로 짓는다. 올린 파일의 이름에는 개인정보나, 주소에 쓸 수 없는 글자가 있을 수 있다.
        String name = UUID.randomUUID() + "." + type.getExtension();
        imageStorage.save(name, type, cleaned);
        return new ImageResponse(properties.baseUrl() + "/" + name);
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] clean(ImageType type, byte[] data) {
        try {
            return ImageMetadataCleaner.clean(type, data);
        } catch (BrokenImageException e) {
            throw ImageApiException.typeNotAllowed();
        }
    }
}
