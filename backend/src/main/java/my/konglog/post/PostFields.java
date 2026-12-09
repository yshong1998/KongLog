package my.konglog.post;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 글에 사람이 써 넣는 칸(제목, 슬러그, 요약, 본문)의 값. 입력 규칙을 통과하고 다듬은 값만 담는다.
 *
 * <p>{@link #of}로만 만든다.
 *
 * @param title 제목. 앞뒤 공백을 지운 값이다
 * @param slug 슬러그. 정하지 않았으면 null이다
 * @param summary 요약. 앞뒤 공백을 지운 값이고, 비어 있으면 빈 문자열이다
 * @param content 본문. 받은 그대로이고, 비어 있으면 빈 문자열이다
 */
record PostFields(String title, String slug, String summary, String content) {

    /** DB의 varchar 길이와 같다. 글자 수(코드 포인트)로 센다. */
    static final int MAX_TITLE_LENGTH = 200;

    static final int MAX_SLUG_LENGTH = 200;
    static final int MAX_SUMMARY_LENGTH = 500;

    /**
     * 슬러그에 쓸 수 있는 모양. 영문 소문자와 숫자로 된 낱말을 하이픈 하나로 잇는다. 예: jpa-n-plus-one
     *
     * <p>하이픈으로 시작하거나 끝날 수 없고, 하이픈이 이어질 수 없다.
     */
    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    /**
     * 받은 값을 확인하고 다듬는다.
     *
     * @throws PostApiException 입력 규칙을 어겼을 때(400). 어긴 칸의 이름이 담긴다
     */
    static PostFields of(String title, String slug, String summary, String content) {
        return new PostFields(checkedTitle(title), checkedSlug(slug), checkedSummary(summary), checkedContent(content));
    }

    /** 게시하려면 있어야 하는데 비어 있는 칸의 이름들. */
    List<String> missingForPublish() {
        return Post.missingForPublish(slug, summary, content);
    }

    private static String checkedTitle(String title) {
        if (title == null) {
            throw PostApiException.invalidInput("title", "제목이 없다");
        }
        // 공백을 먼저 지운다. 줄바꿈과 탭은 공백이면서 제어 문자라서, 검사를 먼저 하면 끝에 줄바꿈이 붙은 제목만
        // 거절된다.
        String stripped = title.strip();
        if (stripped.isEmpty()) {
            throw PostApiException.invalidInput("title", "제목이 없다");
        }
        if (length(stripped) > MAX_TITLE_LENGTH) {
            throw PostApiException.invalidInput("title", "제목은 " + MAX_TITLE_LENGTH + "자 이하다");
        }
        if (stripped.chars().anyMatch(PostFields::isLineBreakOrControl)) {
            throw PostApiException.invalidInput("title", "제목에 줄바꿈이나 제어 문자를 쓸 수 없다");
        }
        return stripped;
    }

    private static String checkedSlug(String slug) {
        if (slug == null || slug.isEmpty()) {
            return null;
        }
        // 길이를 먼저 본다. 아주 긴 값을 글자 규칙에 대 보지 않는다.
        if (slug.length() > MAX_SLUG_LENGTH) {
            throw PostApiException.invalidInput("slug", "슬러그는 " + MAX_SLUG_LENGTH + "자 이하다");
        }
        // 고쳐서 저장하지 않는다. 보낸 값과 저장된 값이 달라지면 주소가 생각과 다르게 정해진다.
        if (!SLUG.matcher(slug).matches()) {
            throw PostApiException.invalidInput(
                    "slug", "슬러그는 영문 소문자, 숫자, 하이픈만 쓰고, 하이픈은 낱말 사이에 하나씩만 쓴다");
        }
        return slug;
    }

    private static String checkedSummary(String summary) {
        if (summary == null) {
            return "";
        }
        String stripped = summary.strip();
        if (length(stripped) > MAX_SUMMARY_LENGTH) {
            throw PostApiException.invalidInput("summary", "요약은 " + MAX_SUMMARY_LENGTH + "자 이하다");
        }
        if (stripped.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t')) {
            throw PostApiException.invalidInput("summary", "요약에 제어 문자를 쓸 수 없다");
        }
        return stripped;
    }

    private static String checkedContent(String content) {
        if (content == null) {
            return "";
        }
        // null 글자는 DB가 받지 못한다. 그대로 넘기면 500이 난다.
        if (content.indexOf('\u0000') >= 0) {
            throw PostApiException.invalidInput("content", "본문에 null 글자를 쓸 수 없다");
        }
        return content;
    }

    private static int length(String value) {
        return value.codePointCount(0, value.length());
    }

    /** 제어 문자(줄바꿈, 탭, null 글자 등)이거나 유니코드의 줄 나눔 글자(U+2028, U+2029)인지. */
    private static boolean isLineBreakOrControl(int c) {
        return Character.isISOControl(c) || c == ' ' || c == ' ';
    }
}
