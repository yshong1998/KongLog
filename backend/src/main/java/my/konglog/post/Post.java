package my.konglog.post;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import my.konglog.tag.Tag;

/**
 * 블로그 글. 본문은 마크다운 원문으로 저장한다.
 *
 * <p>글을 바꾸는 메서드({@link #update}, {@link #publish}, {@link #unpublish})는 지금 시각을 받아 마지막 수정
 * 시각에 적는다. 바꾸는 메서드를 새로 만들 때도 마지막 수정 시각을 함께 바꿔야 한다. 자동으로 바뀌지 않는다.
 */
@Entity
@Table(name = "post")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 쓰는 기본 생성자
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    /** 주소에 쓰는 영문 이름. 중복될 수 없다. 초안은 아직 정하지 않아 null일 수 있다. */
    private String slug;

    /** 요약. 비어 있으면 빈 문자열이다. */
    private String summary;

    /** 본문. 비어 있으면 빈 문자열이다. */
    private String content;

    @Enumerated(EnumType.STRING)
    private PostStatus status;

    /**
     * 발행일. 처음 게시한 시각이다. 한 번도 게시하지 않았으면 null이다.
     *
     * <p>게시를 취소해도 지우지 않는다. 다시 게시할 때 처음 날짜를 유지하기 위해서다. 그래서 게시 중인지는 이
     * 값이 아니라 {@link #status}로 판단한다.
     */
    private Instant publishedAt;

    private Instant createdAt;

    /** 마지막 수정 시각. 무엇이든 바뀌면 달라진다. 관리자 화면의 정렬에 쓴다. */
    private Instant updatedAt;

    /**
     * 수정일. 한 번이라도 게시한 글의 본문을 고친 시각이다. 고친 적이 없으면 null이다. 독자에게 "수정일"로 보여
     * 준다.
     */
    private Instant editedAt;

    /**
     * 버전. 글이 바뀌어 저장될 때마다 JPA가 1씩 늘린다. 태그만 바뀌어도 늘어난다.
     *
     * <p>에디터가 글을 읽을 때 받은 버전을 저장할 때 함께 보낸다. 그 사이 다른 곳에서 글이 바뀌었으면 이 값이
     * 달라져 있다.
     */
    @Version
    private long version;

    @ManyToMany
    @JoinTable(
            name = "post_tag",
            joinColumns = @JoinColumn(name = "post_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<Tag> tags = new LinkedHashSet<>();

    private Post(String title, String slug, String summary, String content) {
        this.title = title;
        this.slug = slug;
        this.summary = summary;
        this.content = content;
        this.status = PostStatus.DRAFT;
    }

    /**
     * 새 글은 항상 초안으로 시작한다.
     *
     * @param slug 아직 정하지 않았으면 null
     * @param summary 비어 있으면 빈 문자열
     * @param content 비어 있으면 빈 문자열
     */
    public static Post draft(String title, String slug, String summary, String content) {
        return new Post(title, slug, summary, content);
    }

    /**
     * 게시하려면 있어야 하는데 비어 있는 칸의 이름들. 모두 있으면 빈 목록이다.
     *
     * <p>제목은 초안에도 꼭 있어서 여기서 보지 않는다.
     */
    static List<String> missingForPublish(String slug, String summary, String content) {
        List<String> missing = new ArrayList<>();
        if (slug == null || slug.isBlank()) {
            missing.add("slug");
        }
        if (summary == null || summary.isBlank()) {
            missing.add("summary");
        }
        if (content == null || content.isBlank()) {
            missing.add("content");
        }
        return missing;
    }

    /** 이 글을 게시하려면 있어야 하는데 비어 있는 칸의 이름들. */
    public List<String> missingForPublish() {
        return missingForPublish(slug, summary, content);
    }

    /**
     * 제목, 슬러그, 요약, 본문, 태그를 통째로 바꾼다. 바뀐 것이 없으면 아무것도 하지 않는다.
     *
     * <p>한 번이라도 게시한 글의 본문이 바뀌면 수정일을 적는다. 게시를 취소한 동안 고쳐도 적는다. 다시 게시하면
     * 발행일은 처음 날짜 그대로인데 내용은 달라져 있기 때문이다.
     *
     * @param tags 이 글에 붙어 있어야 할 태그 전부
     * @param now 지금 시각
     * @throws IllegalStateException 게시 글인데 슬러그, 요약, 본문 중 빈 것이 있을 때
     */
    public void update(String title, String slug, String summary, String content, Set<Tag> tags, Instant now) {
        boolean contentChanged = !this.content.equals(content);
        boolean tagsChanged = !this.tags.equals(tags);
        boolean changed = contentChanged
                || tagsChanged
                || !this.title.equals(title)
                || !Objects.equals(this.slug, slug)
                || !this.summary.equals(summary);
        if (!changed) {
            return;
        }
        if (status == PostStatus.PUBLISHED
                && !missingForPublish(slug, summary, content).isEmpty()) {
            throw new IllegalStateException("게시 글의 슬러그, 요약, 본문은 비울 수 없다");
        }
        this.title = title;
        this.slug = slug;
        this.summary = summary;
        this.content = content;
        if (tagsChanged) {
            this.tags.retainAll(tags);
            this.tags.addAll(tags);
        }
        if (contentChanged && publishedAt != null) {
            this.editedAt = now;
        }
        this.updatedAt = now;
    }

    /**
     * 글을 게시 상태로 바꾼다. 이미 게시 글이면 아무것도 하지 않는다.
     *
     * <p>발행일은 처음 게시할 때만 적는다. 게시를 취소했다가 다시 게시해도 처음 날짜를 유지한다.
     *
     * @param now 지금 시각
     * @throws IllegalStateException 슬러그, 요약, 본문 중 빈 것이 있을 때
     */
    public void publish(Instant now) {
        if (status == PostStatus.PUBLISHED) {
            return;
        }
        if (!missingForPublish().isEmpty()) {
            throw new IllegalStateException("게시하려면 슬러그, 요약, 본문이 모두 있어야 한다");
        }
        this.status = PostStatus.PUBLISHED;
        if (publishedAt == null) {
            this.publishedAt = now;
        }
        this.updatedAt = now;
    }

    /**
     * 게시를 취소해 초안으로 되돌린다. 이미 초안이면 아무것도 하지 않는다. 발행일은 지우지 않는다.
     *
     * @param now 지금 시각
     */
    public void unpublish(Instant now) {
        if (status == PostStatus.DRAFT) {
            return;
        }
        this.status = PostStatus.DRAFT;
        this.updatedAt = now;
    }

    public void addTag(Tag tag) {
        tags.add(tag);
    }

    @PrePersist
    void onCreate() {
        // DB는 시각을 100만분의 1초까지만 저장한다. 그보다 잘게 적어 두면 저장한 직후의 값과 다시 읽은 값이 다르다.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        createdAt = now;
        updatedAt = now;
    }

    /** 밖에서 고칠 수 없는 Set을 돌려준다. 태그는 addTag와 update로만 바꾼다. 그래서 Lombok에 맡기지 않고 직접 쓴다. */
    public Set<Tag> getTags() {
        return Collections.unmodifiableSet(tags);
    }
}
