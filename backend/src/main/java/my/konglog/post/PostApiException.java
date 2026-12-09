package my.konglog.post;

import java.util.List;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 글을 쓰고 고치는 API가 요청을 받아들일 수 없을 때 던진다. 어떤 응답으로 바꿀지는 {@link PostApiExceptionHandler}가
 * 정한다.
 *
 * <p>화면이 같은 상태 코드의 오류를 구분할 수 있게 {@code code}를 담는다. 409는 슬러그가 겹칠 때와 버전이 다를 때
 * 두 가지다.
 */
@Getter
public class PostApiException extends RuntimeException {

    private final HttpStatus status;

    /** 오류의 종류. 화면이 이 값으로 분기한다. */
    private final String code;

    /** 입력 규칙을 어긴 칸의 이름. INVALID_INPUT에만 있다. */
    private final String field;

    /** 게시에 필요한데 빈 칸의 이름들. MISSING_FOR_PUBLISH에만 있다. */
    private final List<String> missing;

    /** 지금 버전. VERSION_CONFLICT에만 있다. */
    private final Long currentVersion;

    private PostApiException(
            HttpStatus status, String code, String message, String field, List<String> missing, Long currentVersion) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
        this.missing = missing;
        this.currentVersion = currentVersion;
    }

    /** 입력 규칙을 어겼다. */
    public static PostApiException invalidInput(String field, String message) {
        return new PostApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message, field, null, null);
    }

    /** 게시에 필요한 칸이 비어 있다. */
    public static PostApiException missingForPublish(List<String> missing) {
        return new PostApiException(
                HttpStatus.BAD_REQUEST,
                "MISSING_FOR_PUBLISH",
                "게시 글에는 슬러그, 요약, 본문이 모두 있어야 한다",
                null,
                List.copyOf(missing),
                null);
    }

    public static PostApiException notFound() {
        return new PostApiException(HttpStatus.NOT_FOUND, "POST_NOT_FOUND", "글을 찾을 수 없다", null, null, null);
    }

    /**
     * 초안 API가 다룰 수 있는 글이 아니다. 없는 글이거나 게시된 글이다.
     *
     * <p>둘을 같은 응답으로 알린다. 초안 API에서는 게시된 글이 없는 글과 같다.
     */
    public static PostApiException draftNotFound() {
        return new PostApiException(
                HttpStatus.NOT_FOUND,
                "DRAFT_NOT_FOUND",
                "초안을 찾을 수 없다. 없는 글이거나 게시된 글이다. 게시된 글은 초안 API로 읽거나 고칠 수 없다",
                null,
                null,
                null);
    }

    /** 다른 글이 같은 슬러그를 쓰고 있다. */
    public static PostApiException slugDuplicated() {
        return new PostApiException(
                HttpStatus.CONFLICT, "SLUG_DUPLICATED", "다른 글이 같은 슬러그를 쓰고 있다", null, null, null);
    }

    /** 읽은 뒤에 글이 바뀌었다. */
    public static PostApiException versionConflict(long currentVersion) {
        return new PostApiException(
                HttpStatus.CONFLICT, "VERSION_CONFLICT", "읽은 뒤에 글이 바뀌었다", null, null, currentVersion);
    }
}
