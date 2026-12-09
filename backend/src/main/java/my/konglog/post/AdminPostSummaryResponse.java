package my.konglog.post;

import java.time.Instant;
import java.util.List;

/**
 * 관리자 글 목록의 글 하나. 본문과 요약은 담지 않는다.
 *
 * @param slug 슬러그. 정하지 않은 초안은 null이다
 * @param tags 태그 이름들. 이름순이고, 태그가 없으면 빈 목록이다
 * @param updatedAt 마지막 수정 시각. 무엇이든 바뀌면 달라진다
 * @param publishedAt 발행일. 처음 게시한 시각이다. 한 번도 게시하지 않았으면 null이다. 게시를 취소해도 남는다
 */
public record AdminPostSummaryResponse(
        Long id, String title, String slug, PostStatus status, List<String> tags, Instant updatedAt, Instant publishedAt) {

    /** @param tagNames 이 글의 태그 이름들. 순서는 상관없고, 여기서 이름순으로 맞춘다 */
    static AdminPostSummaryResponse of(AdminPostRow row, List<String> tagNames) {
        return new AdminPostSummaryResponse(
                row.id(),
                row.title(),
                row.slug(),
                row.status(),
                tagNames.stream().sorted().toList(),
                row.updatedAt(),
                row.publishedAt());
    }
}
