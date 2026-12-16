package my.konglog.tag;

/**
 * 관리자용 태그 목록의 태그 하나.
 *
 * <p>칸의 이름은 독자용({@link TagResponse})과 같지만 글 수를 세는 기준이 다르다.
 *
 * @param name 태그 이름
 * @param postCount 이 태그가 붙은 글의 수. 초안도 센다. 어느 글에도 붙지 않은 태그는 0이다
 */
public record AdminTagResponse(String name, long postCount) {
}
