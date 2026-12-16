package my.konglog.tag;

import java.util.List;

/**
 * 관리자용 태그 목록 응답.
 *
 * @param tags 모든 태그. 이름순이고, 없으면 빈 목록이다
 */
public record AdminTagListResponse(List<AdminTagResponse> tags) {
}
