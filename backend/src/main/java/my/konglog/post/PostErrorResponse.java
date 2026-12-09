package my.konglog.post;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Date;
import java.util.List;

/**
 * 글을 쓰고 고치는 API의 오류 응답.
 *
 * <p>앞의 네 칸(timestamp, status, error, path)은 다른 오류 응답에도 있는 공통 칸이다. Spring Boot가 기본으로
 * 만드는 오류 응답과 이름과 뜻이 같다. 여기에 code와 message를 더하고, 오류의 종류에 따라 나머지 칸이 붙는다.
 * 값이 없는 칸은 응답에 나오지 않는다.
 *
 * @param error 상태 코드의 이름. 예: Conflict
 * @param path 요청한 주소
 * @param code 오류의 종류. 화면이 이 값으로 분기한다
 * @param message 개발하며 읽는 설명. 화면에 그대로 보여 주는 값이 아니다
 * @param field 입력 규칙을 어긴 칸의 이름
 * @param missing 게시에 필요한데 빈 칸의 이름들
 * @param currentVersion 지금 버전
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PostErrorResponse(
        Date timestamp,
        int status,
        String error,
        String path,
        String code,
        String message,
        String field,
        List<String> missing,
        Long currentVersion) {

    static PostErrorResponse of(PostApiException exception, String path) {
        return new PostErrorResponse(
                new Date(),
                exception.getStatus().value(),
                exception.getStatus().getReasonPhrase(),
                path,
                exception.getCode(),
                exception.getMessage(),
                exception.getField(),
                exception.getMissing(),
                exception.getCurrentVersion());
    }
}
