package my.konglog.post;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** {@link PostApiException}을 오류 응답으로 바꾼다. */
@RestControllerAdvice
public class PostApiExceptionHandler {

    @ExceptionHandler(PostApiException.class)
    ResponseEntity<PostErrorResponse> handle(PostApiException exception, HttpServletRequest request) {
        return ResponseEntity.status(exception.getStatus())
                .body(PostErrorResponse.of(exception, request.getRequestURI()));
    }
}
