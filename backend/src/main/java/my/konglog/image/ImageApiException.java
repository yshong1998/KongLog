package my.konglog.image;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** 이미지를 받을 수 없을 때 던진다. 어떤 응답으로 바꿀지는 {@link ImageApiExceptionHandler}가 정한다. */
@Getter
public class ImageApiException extends RuntimeException {

    private final HttpStatus status;

    /** 오류의 종류. 화면이 이 값으로 분기한다. */
    private final String code;

    private ImageApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    static ImageApiException fileMissing() {
        return new ImageApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_INPUT",
                "이미지 파일이 없거나 비어 있다. multipart/form-data 형식으로 file 칸에 파일 하나를 넣는다");
    }

    static ImageApiException typeNotAllowed() {
        return new ImageApiException(
                HttpStatus.BAD_REQUEST,
                "IMAGE_TYPE_NOT_ALLOWED",
                "PNG, JPEG, WebP, GIF 이미지만 받는다. 파일 이름이 아니라 내용으로 확인한다. 깨진 파일도 받지 않는다");
    }

    static ImageApiException tooLarge() {
        return new ImageApiException(HttpStatus.CONTENT_TOO_LARGE, "IMAGE_TOO_LARGE", "이미지는 10MB 이하만 받는다");
    }

    static ImageApiException uploadFailed() {
        return new ImageApiException(
                HttpStatus.BAD_GATEWAY, "IMAGE_UPLOAD_FAILED", "이미지를 저장하지 못했다. 잠시 뒤에 다시 해 본다");
    }

    static ImageApiException storageNotConfigured() {
        return new ImageApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "IMAGE_STORAGE_NOT_CONFIGURED",
                "서버에 이미지를 둘 곳이 설정되어 있지 않다. 다시 해 봐도 같다");
    }
}
