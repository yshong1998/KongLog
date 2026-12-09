package my.konglog.post;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import my.konglog.tag.Tag;

/**
 * 초안 API가 내려주는 초안 한 편.
 *
 * <p>상태는 담지 않는다. 이 API가 다루는 글은 모두 초안이다.
 *
 * @param slug 슬러그. 정하지 않았으면 null이다
 * @param summary 요약. 비어 있으면 빈 문자열이다
 * @param content 본문. 마크다운 원문 그대로다. 비어 있으면 빈 문자열이다
 * @param tags 태그 이름들. 이름순이고, 태그가 없으면 빈 목록이다
 * @param updatedAt 마지막 수정 시각. 무엇이든 바뀌면 달라진다
 */
@Schema(description = "초안 한 편")
public record DraftResponse(
        @Schema(description = "글의 id. 조회하고 고칠 때 주소에 넣는다.", example = "42") Long id,
        @Schema(description = "제목", example = "JPA N+1 문제를 만났을 때") String title,
        @Schema(description = "슬러그. 정하지 않았으면 null이다.", example = "jpa-n-plus-one", nullable = true)
                String slug,
        @Schema(
                        description = "요약. 비어 있으면 빈 문자열이다.",
                        example = "연관된 엔티티를 읽을 때 조회가 글 수만큼 더 나가는 문제와 고친 방법.")
                String summary,
        @Schema(
                        description = "본문. 마크다운 원문 그대로다. 비어 있으면 빈 문자열이다.",
                        example = "## 문제\n\n글 목록을 읽는데 조회가 21번 나갔다.\n\n## 원인\n\n...")
                String content,
        @Schema(
                        description = "태그 이름들. 저장된 표기 그대로이고 이름순이다. 태그가 없으면 빈 목록이다.",
                        example = "[\"JPA\", \"Spring Boot\"]")
                List<String> tags,
        @Schema(description = "마지막 수정 시각(UTC). 무엇이든 바뀌면 달라진다.", example = "2026-12-09T05:12:30.123456Z")
                Instant updatedAt) {

    static DraftResponse from(Post post) {
        return new DraftResponse(
                post.getId(),
                post.getTitle(),
                post.getSlug(),
                post.getSummary(),
                post.getContent(),
                post.getTags().stream().map(Tag::getName).sorted().toList(),
                post.getUpdatedAt());
    }
}
