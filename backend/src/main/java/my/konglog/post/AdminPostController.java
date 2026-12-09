package my.konglog.post;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자가 글을 쓰고, 고치고, 게시하고, 지우는 API. 초안도 다룬다.
 *
 * <p>관리자만 부를 수 있다. 권한은 SecurityConfig가 주소(/api/admin/)로 막는다. 로그인하지 않았으면 401, 관리자가
 * 아니면 403이다.
 *
 * <p>글은 슬러그가 아니라 id로 가리킨다. 초안은 슬러그가 없을 수 있다.
 */
@RestController
@RequestMapping("/api/admin/posts")
@RequiredArgsConstructor
public class AdminPostController {

    private final AdminPostService adminPostService;

    /**
     * 글 목록. 초안을 포함한 전체를 마지막 수정 시각 최신순으로 한 번에 내려준다. 본문은 없다.
     *
     * @param status DRAFT면 초안만, PUBLISHED면 게시 글만. 없으면 전체다. 다른 값은 400이다
     */
    @GetMapping
    public AdminPostListResponse list(@RequestParam(required = false) PostStatus status) {
        return adminPostService.getPosts(status);
    }

    /** 새 글을 초안으로 만든다. 제목만 있으면 된다. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminPostResponse create(@RequestBody AdminPostRequest request) {
        return adminPostService.create(request);
    }

    /** 글 한 편. 초안도 읽는다. */
    @GetMapping("/{id}")
    public AdminPostResponse get(@PathVariable long id) {
        return adminPostService.getPost(id);
    }

    /**
     * 제목, 슬러그, 요약, 본문, 태그를 통째로 바꾼다.
     *
     * <p>요청의 version이 지금 버전과 다르면 저장하지 않고 409다. 글을 읽은 뒤에 다른 곳에서 글이 바뀐 것이다.
     *
     * @param overwrite true면 버전을 확인하지 않고 저장한다. 사용자가 "덮어쓰기"를 고른 경우에 쓴다
     */
    @PutMapping("/{id}")
    public AdminPostResponse update(
            @PathVariable long id,
            @RequestParam(defaultValue = "false") boolean overwrite,
            @RequestBody AdminPostRequest request) {
        return adminPostService.update(id, request, overwrite);
    }

    /** 게시한다. 제목, 슬러그, 요약, 본문이 모두 있어야 한다. */
    @PostMapping("/{id}/publish")
    public AdminPostResponse publish(@PathVariable long id) {
        return adminPostService.publish(id);
    }

    /** 게시를 취소해 초안으로 되돌린다. 독자에게 보이지 않게 된다. */
    @PostMapping("/{id}/unpublish")
    public AdminPostResponse unpublish(@PathVariable long id) {
        return adminPostService.unpublish(id);
    }

    /** 글을 지운다. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        adminPostService.delete(id);
    }
}
