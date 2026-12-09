package my.konglog.post;

import java.util.List;

/**
 * 관리자 글 목록 응답. 나누지 않고 한 번에 내려준다.
 *
 * @param posts 마지막 수정 시각 최신순. 없으면 빈 목록이다
 */
public record AdminPostListResponse(List<AdminPostSummaryResponse> posts) {
}
