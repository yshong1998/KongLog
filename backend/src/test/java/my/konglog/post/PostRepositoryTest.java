package my.konglog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Set;
import my.konglog.tag.Tag;
import my.konglog.tag.TagRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 글이 테이블에 저장되고 다시 읽히는지 확인한다.
 * 테스트마다 트랜잭션을 되돌리므로 DB에 데이터가 남지 않는다.
 */
@SpringBootTest
@Transactional
class PostRepositoryTest {

    @Autowired
    PostRepository postRepository;

    @Autowired
    TagRepository tagRepository;

    @Autowired
    EntityManager entityManager;

    @Test
    void 새_글은_초안으로_저장되고_발행일이_없다() {
        Post saved = postRepository.save(Post.draft("제목", "first-post", "요약", "# 본문"));
        flushAndClear();

        Post found = postRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getTitle()).isEqualTo("제목");
        assertThat(found.getSlug()).isEqualTo("first-post");
        assertThat(found.getSummary()).isEqualTo("요약");
        assertThat(found.getContent()).isEqualTo("# 본문");
        assertThat(found.getStatus()).isEqualTo(PostStatus.DRAFT);
        assertThat(found.getPublishedAt()).isNull();
        assertThat(found.getEditedAt()).isNull();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
    }

    @Test
    void 게시하면_상태와_발행일이_저장된다() {
        Instant publishedAt = Instant.parse("2026-11-21T09:00:00Z");
        Post post = Post.draft("제목", "published-post", "요약", "본문");
        post.publish(publishedAt);
        postRepository.save(post);
        flushAndClear();

        Post found = postRepository.findById(post.getId()).orElseThrow();

        assertThat(found.getStatus()).isEqualTo(PostStatus.PUBLISHED);
        assertThat(found.getPublishedAt()).isEqualTo(publishedAt);
    }

    @Test
    void 글에_붙인_태그가_함께_저장된다() {
        Tag spring = tagRepository.save(new Tag("Spring"));
        Tag jpa = tagRepository.save(new Tag("JPA"));
        Post post = Post.draft("제목", "tagged-post", "요약", "본문");
        post.addTag(spring);
        post.addTag(jpa);
        postRepository.save(post);
        flushAndClear();

        Post found = postRepository.findById(post.getId()).orElseThrow();

        assertThat(found.getTags()).extracting(Tag::getName).containsExactlyInAnyOrder("Spring", "JPA");
    }

    @Test
    void 글을_바꾸면_그때_넘긴_시각이_마지막_수정_시각이_되고_버전이_달라진다() {
        Post post = postRepository.save(Post.draft("제목", "updated-post", "요약", "본문"));
        flushAndClear();
        Post found = postRepository.findById(post.getId()).orElseThrow();
        long versionBefore = found.getVersion();
        Instant now = found.getUpdatedAt().plusSeconds(60);

        found.publish(now);
        flushAndClear();

        Post updated = postRepository.findById(post.getId()).orElseThrow();
        assertThat(updated.getUpdatedAt()).isEqualTo(now);
        assertThat(updated.getCreatedAt()).isEqualTo(found.getCreatedAt());
        assertThat(updated.getVersion()).isNotEqualTo(versionBefore);
    }

    @Test
    void 태그만_바꿔도_버전이_달라진다() {
        Tag spring = tagRepository.save(new Tag("Spring"));
        Post post = postRepository.save(Post.draft("제목", "tag-only", "요약", "본문"));
        flushAndClear();
        Post found = postRepository.findById(post.getId()).orElseThrow();
        long versionBefore = found.getVersion();

        found.update("제목", "tag-only", "요약", "본문", Set.of(spring), found.getUpdatedAt().plusSeconds(60));
        flushAndClear();

        Post updated = postRepository.findById(post.getId()).orElseThrow();
        assertThat(updated.getVersion()).isNotEqualTo(versionBefore);
        assertThat(updated.getTags()).extracting(Tag::getName).containsExactly("Spring");
    }

    @Test
    void 슬러그가_없는_초안을_여러_개_저장할_수_있다() {
        postRepository.saveAndFlush(Post.draft("첫 초안", null, "", ""));
        Post second = postRepository.saveAndFlush(Post.draft("둘째 초안", null, "", ""));
        flushAndClear();

        assertThat(postRepository.findById(second.getId()).orElseThrow().getSlug()).isNull();
    }

    @Test
    void 슬러그가_없는_글은_게시_상태로_저장할_수_없다() {
        Post post = postRepository.saveAndFlush(Post.draft("초안", null, "요약", "본문"));

        // 엔티티의 검사를 건너뛰고 DB에 직접 넣어도 DB의 규칙(ck_post_published_slug)이 막는다.
        assertThatThrownBy(() -> entityManager
                        .createNativeQuery(
                                "update post set status = 'PUBLISHED', published_at = now() where id = :id")
                        .setParameter("id", post.getId())
                        .executeUpdate())
                .hasMessageContaining("ck_post_published_slug");
    }

    @Test
    void 같은_슬러그로는_저장할_수_없다() {
        postRepository.saveAndFlush(Post.draft("첫 글", "same-slug", "요약", "본문"));

        assertThatThrownBy(() -> postRepository.saveAndFlush(Post.draft("둘째 글", "same-slug", "요약", "본문")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** 쌓아 둔 변경을 DB에 보내고 메모리의 엔티티를 비운다. 그래야 다음 조회가 DB에서 다시 읽는다. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
