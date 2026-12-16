package my.konglog.image;

import java.util.Date;

/**
 * 이미지 업로드의 오류 응답.
 *
 * <p>앞의 네 칸(timestamp, status, error, path)은 다른 오류 응답에도 있는 공통 칸이다.
 *
 * @param error 상태 코드의 이름. 예: Bad Request
 * @param path 요청한 주소
 * @param code 오류의 종류. 화면이 이 값으로 분기한다
 * @param message 개발하며 읽는 설명. 화면에 그대로 보여 주는 값이 아니다
 */
public record ImageErrorResponse(Date timestamp, int status, String error, String path, String code, String message) {

    static ImageErrorResponse of(ImageApiException exception, String path) {
        return new ImageErrorResponse(
                new Date(),
                exception.getStatus().value(),
                exception.getStatus().getReasonPhrase(),
                path,
                exception.getCode(),
                exception.getMessage());
    }
}
