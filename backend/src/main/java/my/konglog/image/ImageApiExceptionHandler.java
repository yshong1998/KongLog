package my.konglog.image;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 이미지 업로드의 오류를 응답으로 바꾼다.
 *
 * <p>너무 큰 파일과 읽을 수 없는 요청은 컨트롤러의 코드가 돌기 전에 Spring이 알아챈다. 그래서 여기서 잡는다.
 * 파일을 받는 API는 이미지 업로드뿐이다.
 */
@RestControllerAdvice
public class ImageApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ImageApiExceptionHandler.class);

    @ExceptionHandler(ImageApiException.class)
    ResponseEntity<ImageErrorResponse> handle(ImageApiException exception, HttpServletRequest request) {
        return ResponseEntity.status(exception.getStatus())
                .body(ImageErrorResponse.of(exception, request.getRequestURI()));
    }

    /** 파일이 최대 크기를 넘었다. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ImageErrorResponse> handleTooLarge(HttpServletRequest request) {
        return handle(ImageApiException.tooLarge(), request);
    }

    /** file 칸이 없다. 파일을 받는 칸이 없을 때만 나는 오류다. */
    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<ImageErrorResponse> handleMissing(HttpServletRequest request) {
        return handle(ImageApiException.fileMissing(), request);
    }

    /** 파일을 보내는 형식(multipart/form-data)이 깨져서 읽을 수 없다. */
    @ExceptionHandler(MultipartException.class)
    ResponseEntity<ImageErrorResponse> handleUnreadable(MultipartException exception, HttpServletRequest request) {
        log.warn("올린 파일을 읽지 못했다.", exception);
        return handle(ImageApiException.fileMissing(), request);
    }
}
