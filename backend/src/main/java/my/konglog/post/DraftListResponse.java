package my.konglog.post;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 초안 목록 응답. 나누지 않고 한 번에 내려준다.
 *
 * @param drafts 마지막 수정 시각 최신순. 없으면 빈 목록이다
 */
@Schema(description = "초안 목록")
public record DraftListResponse(
        @Schema(description = "초안들. 마지막 수정 시각 최신순이다. 없으면 빈 목록이다.") List<DraftSummaryResponse> drafts) {
}
