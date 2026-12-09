package my.konglog.post;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 초안 API의 기능. 초안을 만들고, 읽고, 고친다.
 *
 * <p>초안 상태인 글만 다룬다. 게시된 글은 없는 글과 똑같이 404로 알린다. 게시하거나 지우는 기능은 없다. 검토하지
 * 않은 글이 공개되는 일을 막기 위해서다. 게시와 삭제는 관리자 글 API({@link AdminPostService})에만 있다.
 *
 * <p>입력 규칙(제목, 슬러그, 요약, 본문, 태그 이름)은 관리자 글 API와 같다.
 */
@Service
@RequiredArgsConstructor
public class DraftService {

    private final PostRepository postRepository;

    private final PostWriter postWriter;

    /** 초안 목록. 초안 상태인 글만 나오고, 마지막 수정 시각 최신순이다. */
    @Transactional(readOnly = true)
    public DraftListResponse getDrafts() {
        List<AdminPostRow> rows = postRepository.findAllForAdminByStatus(PostStatus.DRAFT);

        Map<Long, List<String>> tagNamesByPostId = rows.isEmpty()
                ? Map.of()
                : postRepository.findTagNames(rows.stream().map(AdminPostRow::id).toList()).stream()
                        .collect(groupingBy(PostTagName::postId, mapping(PostTagName::tagName, toList())));

        return new DraftListResponse(rows.stream()
                .map(row -> DraftSummaryResponse.of(row, tagNamesByPostId.getOrDefault(row.id(), List.of())))
                .toList());
    }

    /** 초안 한 편. 없는 글이거나 게시된 글이면 404다. */
    @Transactional(readOnly = true)
    public DraftResponse getDraft(long id) {
        return postRepository
                .findWithTagsById(id)
                .filter(DraftService::isDraft)
                .map(DraftResponse::from)
                .orElseThrow(PostApiException::draftNotFound);
    }

    /** 새 글을 초안으로 만든다. 제목만 있으면 된다. */
    @Transactional
    public DraftResponse create(DraftRequest request) {
        PostFields fields = PostFields.of(request.title(), request.slug(), request.summary(), request.content());
        if (fields.slug() != null && postRepository.existsBySlug(fields.slug())) {
            throw PostApiException.slugDuplicated();
        }

        Post post = Post.draft(fields.title(), fields.slug(), fields.summary(), fields.content());
        postWriter.tags(request.tags()).forEach(post::addTag);
        return DraftResponse.from(postWriter.save(post));
    }

    /**
     * 제목, 슬러그, 요약, 본문, 태그를 통째로 바꾼다. 상태는 바꾸지 않는다. 없는 글이거나 게시된 글이면 404다.
     *
     * <p>버전을 확인하지 않고 저장한다. 바뀐 것이 있으면 글의 버전이 달라진다. 에디터가 이 글을 열어 두고 있었다면
     * 저장할 때 버전이 달라진 것을 보고 알아챈다.
     *
     * <p>글을 잡아 둔 뒤에 상태를 본다. 관리자가 같은 순간에 게시하면 둘 중 하나가 먼저 끝나고, 게시가 먼저면 이
     * 요청은 게시된 글을 보고 404로 끝난다. 게시된 글이 이 API로 바뀌는 일은 없다.
     */
    @Transactional
    public DraftResponse update(long id, DraftRequest request) {
        Post post = postRepository
                .findForUpdateById(id)
                .filter(DraftService::isDraft)
                .orElseThrow(PostApiException::draftNotFound);
        PostFields fields = PostFields.of(request.title(), request.slug(), request.summary(), request.content());
        if (fields.slug() != null && postRepository.existsBySlugAndIdNot(fields.slug(), id)) {
            throw PostApiException.slugDuplicated();
        }

        post.update(
                fields.title(),
                fields.slug(),
                fields.summary(),
                fields.content(),
                postWriter.tags(request.tags()),
                PostWriter.now());
        return DraftResponse.from(postWriter.save(post));
    }

    private static boolean isDraft(Post post) {
        return post.getStatus() == PostStatus.DRAFT;
    }
}
