package my.konglog.post;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * 초안 목록의 초안 하나. 요약과 본문은 담지 않는다.
 *
 * @param slug 슬러그. 정하지 않았으면 null이다
 * @param tags 태그 이름들. 이름순이고, 태그가 없으면 빈 목록이다
 * @param updatedAt 마지막 수정 시각. 무엇이든 바뀌면 달라진다
 */
@Schema(description = "초안 목록의 초안 하나. 요약과 본문은 없다. 전체 내용은 GET /api/drafts/{id}로 읽는다.")
public record DraftSummaryResponse(
        @Schema(description = "글의 id", example = "42") Long id,
        @Schema(description = "제목", example = "JPA N+1 문제를 만났을 때") String title,
        @Schema(description = "슬러그. 정하지 않았으면 null이다.", example = "jpa-n-plus-one", nullable = true)
                String slug,
        @Schema(description = "태그 이름들. 이름순이다. 태그가 없으면 빈 목록이다.", example = "[\"JPA\", \"Spring Boot\"]")
                List<String> tags,
        @Schema(description = "마지막 수정 시각(UTC)", example = "2026-12-09T05:12:30.123456Z") Instant updatedAt) {

    /** @param tagNames 이 글의 태그 이름들. 순서는 상관없고, 여기서 이름순으로 맞춘다 */
    static DraftSummaryResponse of(AdminPostRow row, List<String> tagNames) {
        return new DraftSummaryResponse(
                row.id(), row.title(), row.slug(), tagNames.stream().sorted().toList(), row.updatedAt());
    }
}
