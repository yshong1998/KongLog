package my.konglog.post;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 초안을 만들거나 고치는 요청. 두 요청의 모양이 같다.
 *
 * <p>상태를 바꾸는 칸은 없다. 요청에 status 같은 다른 칸이 들어 있어도 읽지 않는다. 초안 API로는 게시할 수 없다.
 *
 * @param title 제목. 꼭 있어야 한다
 * @param slug 슬러그. 없거나 비어 있으면 정하지 않은 것이다
 * @param summary 요약. 없으면 비어 있는 것이다
 * @param content 본문. 마크다운 원문. 없으면 비어 있는 것이다
 * @param tags 태그 이름들. 없으면 태그가 없는 것이다
 */
@Schema(description = "초안을 만들거나 고치는 요청. 여기에 없는 칸(status 등)은 넣어도 읽지 않는다.")
public record DraftRequest(
        @Schema(
                        description = "제목. 꼭 있어야 한다. 200자 이하이고 줄바꿈을 쓸 수 없다. 앞뒤 공백은 지우고 저장한다.",
                        example = "JPA N+1 문제를 만났을 때",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String title,
        @Schema(
                        description = "슬러그. 글 주소(/posts/{슬러그})에 쓰는 영문 이름이다. 영문 소문자, 숫자, 하이픈만 쓰고, "
                                + "하이픈은 낱말 사이에 하나씩만 쓴다. 200자 이하이고 다른 글과 겹칠 수 없다. 규칙에 맞지 않으면 "
                                + "고쳐서 저장하지 않고 400으로 거절한다. 없거나 빈 문자열이면 정하지 않은 것이다. 게시하려면 "
                                + "있어야 한다.",
                        example = "jpa-n-plus-one",
                        nullable = true)
                String slug,
        @Schema(
                        description = "요약. 글 목록의 카드와 검색엔진에 보이는 설명에 쓰는 한두 문장이다. 500자 이하. 없으면 "
                                + "비어 있는 것이다. 게시하려면 있어야 한다.",
                        example = "연관된 엔티티를 읽을 때 조회가 글 수만큼 더 나가는 문제와 고친 방법.",
                        nullable = true)
                String summary,
        @Schema(
                        description = "본문. 마크다운 원문 그대로 저장한다. 없으면 비어 있는 것이다. 게시하려면 있어야 한다.",
                        example = "## 문제\n\n글 목록을 읽는데 조회가 21번 나갔다.\n\n## 원인\n\n...",
                        nullable = true)
                String content,
        @Schema(
                        description = "태그 이름들. 이미 있는 태그와 대소문자만 다른 이름이면 새로 만들지 않고 기존 태그를 붙인다"
                                + "(표기는 기존 것). 이름은 1자 이상 50자 이하이고 쉼표, 줄바꿈, 제어 문자를 쓸 수 없다. 앞뒤 "
                                + "공백은 지우고 사이의 연속 공백은 하나로 줄인다. 없으면 태그가 없는 것이다.",
                        example = "[\"JPA\", \"Spring Boot\"]",
                        nullable = true)
                List<String> tags) {
}
