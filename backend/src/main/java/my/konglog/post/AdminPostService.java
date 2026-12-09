package my.konglog.post;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import my.konglog.tag.AdminTagService;
import my.konglog.tag.InvalidTagNameException;
import my.konglog.tag.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자가 글을 쓰고, 고치고, 게시하고, 지우는 기능. 초안도 다룬다.
 *
 * <p>받아들일 수 없는 요청은 {@link PostApiException}으로 알린다.
 */
@Service
@RequiredArgsConstructor
public class AdminPostService {

    /** 슬러그가 겹치지 않게 지키는 DB 규칙의 이름. V1에서 만들었다. */
    private static final String SLUG_UNIQUE_CONSTRAINT = "uq_post_slug";

    private final PostRepository postRepository;

    private final AdminTagService adminTagService;

    /**
     * 초안을 포함한 글 목록. 마지막 수정 시각 최신순이다.
     *
     * @param status 이 상태인 글만 읽는다. null이면 전체다
     */
    @Transactional(readOnly = true)
    public AdminPostListResponse getPosts(PostStatus status) {
        List<AdminPostRow> rows =
                status == null ? postRepository.findAllForAdmin() : postRepository.findAllForAdminByStatus(status);

        Map<Long, List<String>> tagNamesByPostId = rows.isEmpty()
                ? Map.of()
                : postRepository.findTagNames(rows.stream().map(AdminPostRow::id).toList()).stream()
                        .collect(groupingBy(PostTagName::postId, mapping(PostTagName::tagName, toList())));

        return new AdminPostListResponse(rows.stream()
                .map(row -> AdminPostSummaryResponse.of(row, tagNamesByPostId.getOrDefault(row.id(), List.of())))
                .toList());
    }

    /** 글 한 편. 초안도 읽는다. */
    @Transactional(readOnly = true)
    public AdminPostResponse getPost(long id) {
        return postRepository
                .findWithTagsById(id)
                .map(AdminPostResponse::from)
                .orElseThrow(PostApiException::notFound);
    }

    /** 새 글을 초안으로 만든다. 제목만 있으면 된다. */
    @Transactional
    public AdminPostResponse create(AdminPostRequest request) {
        PostFields fields = PostFields.of(request.title(), request.slug(), request.summary(), request.content());
        if (fields.slug() != null && postRepository.existsBySlug(fields.slug())) {
            throw PostApiException.slugDuplicated();
        }

        Post post = Post.draft(fields.title(), fields.slug(), fields.summary(), fields.content());
        tags(request.tags()).forEach(post::addTag);
        return AdminPostResponse.from(save(post));
    }

    /**
     * 제목, 슬러그, 요약, 본문, 태그를 통째로 바꾼다. 상태는 바꾸지 않는다.
     *
     * @param overwrite true면 버전을 확인하지 않고 저장한다. 사용자가 "덮어쓰기"를 고른 경우다
     */
    @Transactional
    public AdminPostResponse update(long id, AdminPostRequest request, boolean overwrite) {
        Post post = lock(id);
        PostFields fields = PostFields.of(request.title(), request.slug(), request.summary(), request.content());
        if (!overwrite) {
            checkVersion(post, request.version());
        }
        if (post.getStatus() == PostStatus.PUBLISHED && !fields.missingForPublish().isEmpty()) {
            throw PostApiException.missingForPublish(fields.missingForPublish());
        }
        if (fields.slug() != null && postRepository.existsBySlugAndIdNot(fields.slug(), id)) {
            throw PostApiException.slugDuplicated();
        }

        post.update(fields.title(), fields.slug(), fields.summary(), fields.content(), tags(request.tags()), now());
        return AdminPostResponse.from(save(post));
    }

    /** 게시한다. 이미 게시 글이면 아무것도 바꾸지 않는다. */
    @Transactional
    public AdminPostResponse publish(long id) {
        Post post = lock(id);
        if (post.getStatus() != PostStatus.PUBLISHED) {
            List<String> missing = post.missingForPublish();
            if (!missing.isEmpty()) {
                throw PostApiException.missingForPublish(missing);
            }
            post.publish(now());
        }
        return AdminPostResponse.from(save(post));
    }

    /** 게시를 취소해 초안으로 되돌린다. 이미 초안이면 아무것도 바꾸지 않는다. */
    @Transactional
    public AdminPostResponse unpublish(long id) {
        Post post = lock(id);
        post.unpublish(now());
        return AdminPostResponse.from(save(post));
    }

    /** 글을 지운다. 되돌릴 수 없다. 글에 붙어 있던 태그는 남는다. */
    @Transactional
    public void delete(long id) {
        postRepository.delete(lock(id));
    }

    /** 고치려는 글을 읽고, 이 트랜잭션이 끝날 때까지 다른 요청이 같은 글을 고치지 못하게 잡아 둔다. */
    private Post lock(long id) {
        return postRepository.findForUpdateById(id).orElseThrow(PostApiException::notFound);
    }

    /** 요청이 보낸 버전이 지금 버전과 같은지 본다. 다르면 읽은 뒤에 글이 바뀐 것이다. */
    private static void checkVersion(Post post, Long requested) {
        if (requested == null) {
            throw PostApiException.invalidInput("version", "버전이 없다. 글을 읽을 때 받은 version을 넣어야 한다");
        }
        if (requested != post.getVersion()) {
            throw PostApiException.versionConflict(post.getVersion());
        }
    }

    private Set<Tag> tags(List<String> names) {
        try {
            return adminTagService.findOrCreate(names == null ? List.of() : names);
        } catch (InvalidTagNameException e) {
            throw PostApiException.invalidInput("tags", e.getMessage());
        }
    }

    /**
     * 바뀐 것을 DB에 바로 보낸다. 응답에 담을 버전이 이때 정해진다.
     *
     * <p>슬러그가 겹치는지는 저장하기 전에 한 번 확인한다. 그래도 같은 슬러그의 요청이 동시에 둘 오면(저장 버튼을
     * 빠르게 두 번 누른 경우) 둘 다 확인을 통과하고, 뒤의 것이 여기서 DB의 규칙에 걸린다. 그때도 409로 알린다.
     */
    private Post save(Post post) {
        try {
            return postRepository.saveAndFlush(post);
        } catch (DataIntegrityViolationException e) {
            String cause = e.getMostSpecificCause().getMessage();
            if (cause != null && cause.contains(SLUG_UNIQUE_CONSTRAINT)) {
                throw PostApiException.slugDuplicated();
            }
            throw e;
        }
    }

    /** 지금 시각. DB가 저장하는 단위(100만분의 1초)에 맞춘다. 그래야 응답의 값과 다시 읽은 값이 같다. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
