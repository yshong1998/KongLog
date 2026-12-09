package my.konglog.post;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import my.konglog.tag.AdminTagService;
import my.konglog.tag.InvalidTagNameException;
import my.konglog.tag.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * 글을 저장할 때 관리자 글 API와 초안 API가 똑같이 하는 일. 두 경로의 규칙이 어긋나지 않게 한곳에 둔다.
 *
 * <p>글을 저장하는 트랜잭션 안에서 부른다.
 */
@Component
@RequiredArgsConstructor
class PostWriter {

    /** 슬러그가 겹치지 않게 지키는 DB 규칙의 이름. V1에서 만들었다. */
    private static final String SLUG_UNIQUE_CONSTRAINT = "uq_post_slug";

    private final PostRepository postRepository;

    private final AdminTagService adminTagService;

    /**
     * 받은 이름의 태그들. 이미 있는 태그는 그대로 쓰고 없는 태그는 새로 만든다. 이름 규칙은 에디터와 초안 API가
     * 같다.
     *
     * @param names 태그 이름들. null이면 태그가 없는 것이다
     * @throws PostApiException 이름 규칙에 맞지 않는 이름이 있을 때(400)
     */
    Set<Tag> tags(List<String> names) {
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
    Post save(Post post) {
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
    static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
