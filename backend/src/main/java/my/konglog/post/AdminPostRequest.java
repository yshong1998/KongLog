package my.konglog.post;

import java.util.List;

/**
 * 글을 만들거나 고치는 요청. 두 요청의 모양이 같다.
 *
 * <p>상태를 바꾸는 칸은 없다. 요청에 status 같은 다른 칸이 들어 있어도 읽지 않는다. 게시와 게시 취소는 따로 있는
 * 주소로 한다.
 *
 * @param title 제목. 꼭 있어야 한다
 * @param slug 슬러그. 없거나 비어 있으면 정하지 않은 것이다
 * @param summary 요약. 없으면 비어 있는 것이다
 * @param content 본문. 마크다운 원문. 없으면 비어 있는 것이다
 * @param tags 태그 이름들. 없으면 태그가 없는 것이다
 * @param version 글을 읽을 때 받은 버전. 고칠 때만 쓴다
 */
public record AdminPostRequest(
        String title, String slug, String summary, String content, List<String> tags, Long version) {
}
