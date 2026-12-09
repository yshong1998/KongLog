package my.konglog.post;

import java.time.Instant;
import java.util.List;
import my.konglog.tag.Tag;

/**
 * 관리자가 보는 글 한 편. 초안도 이 모양이다. 에디터가 글을 읽고 저장할 때 주고받는다.
 *
 * @param slug 슬러그. 정하지 않은 초안은 null이다
 * @param summary 요약. 비어 있으면 빈 문자열이다
 * @param content 본문. 마크다운 원문 그대로다. 비어 있으면 빈 문자열이다
 * @param tags 태그 이름들. 이름순이고, 태그가 없으면 빈 목록이다
 * @param publishedAt 발행일. 처음 게시한 시각이다. 한 번도 게시하지 않았으면 null이다. 게시를 취소해도 남는다
 * @param editedAt 수정일. 한 번이라도 게시한 글의 본문을 고친 시각이다. 고친 적이 없으면 null이다
 * @param updatedAt 마지막 수정 시각. 무엇이든 바뀌면 달라진다
 * @param version 버전. 글이 바뀔 때마다 달라진다. 고칠 때 이 값을 함께 보낸다
 */
public record AdminPostResponse(
        Long id,
        String title,
        String slug,
        String summary,
        String content,
        List<String> tags,
        PostStatus status,
        Instant publishedAt,
        Instant editedAt,
        Instant updatedAt,
        long version) {

    static AdminPostResponse from(Post post) {
        return new AdminPostResponse(
                post.getId(),
                post.getTitle(),
                post.getSlug(),
                post.getSummary(),
                post.getContent(),
                post.getTags().stream().map(Tag::getName).sorted().toList(),
                post.getStatus(),
                post.getPublishedAt(),
                post.getEditedAt(),
                post.getUpdatedAt(),
                post.getVersion());
    }
}
