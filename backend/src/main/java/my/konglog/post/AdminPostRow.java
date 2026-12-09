package my.konglog.post;

import java.time.Instant;

/** 관리자 글 목록 조회가 DB에서 읽어 오는 한 줄. 태그는 따로 읽어 붙인다. */
public record AdminPostRow(Long id, String title, String slug, PostStatus status, Instant updatedAt, Instant publishedAt) {
}
