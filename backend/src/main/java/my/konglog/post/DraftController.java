package my.konglog.post;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 초안 API. 개발 작업을 하던 AI가 글을 초안으로 올리고 다듬을 때 쓴다.
 *
 * <p>요청 헤더의 토큰으로만 부를 수 있다. 권한은 DraftApiSecurityConfig가 주소(/api/drafts)로 막는다. 토큰이
 * 없거나 틀리면 401이다.
 *
 * <p>게시하거나 지우는 주소는 없다. 일부러 만들지 않았다. 여기에 더하지 않는다.
 *
 * <p>이 클래스의 설명 글(@Operation 등)은 API 문서(/api/docs)에 그대로 나온다. AI가 그 문서만 보고 호출한다.
 */
@Tag(name = "초안", description = "초안을 만들고, 읽고, 고친다. 초안 상태인 글만 다룬다. 게시와 삭제는 할 수 없다.")
@ApiResponse(
        responseCode = "401",
        description = "토큰이 없거나 틀리다. 서버에 토큰이 설정되어 있지 않을 때도 401이다.",
        content = @Content)
@RestController
@RequestMapping("/api/drafts")
@RequiredArgsConstructor
public class DraftController {

    private final DraftService draftService;

    @Operation(
            summary = "초안 목록",
            description = "초안 상태인 글만 나온다. 게시된 글은 나오지 않는다. 마지막 수정 시각 최신순이고, 나누지 않고 한 번에 "
                    + "내려준다. 요약과 본문은 없다.")
    @ApiResponse(responseCode = "200", description = "초안 목록. 초안이 없으면 drafts가 빈 목록이다.")
    @GetMapping
    public DraftListResponse list() {
        return draftService.getDrafts();
    }

    @Operation(
            summary = "초안 만들기",
            description = "새 글을 초안으로 만든다. 제목만 있으면 된다. 나머지 칸은 나중에 PUT으로 채울 수 있다. 만든 글은 "
                    + "독자에게 보이지 않는다. 관리자가 관리자 화면에서 게시해야 공개된다.")
    @ApiResponse(responseCode = "201", description = "만든 초안. id를 조회와 수정에 쓴다.")
    @ApiResponse(
            responseCode = "400",
            description = "입력 규칙을 어겼다. code는 INVALID_INPUT이고 field에 어긴 칸의 이름(title, slug, summary, "
                    + "content, tags)이 있다.",
            content = @Content(schema = @Schema(implementation = PostErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "다른 글이 같은 슬러그를 쓰고 있다. code는 SLUG_DUPLICATED다. 게시된 글의 슬러그와도 겹칠 수 없다.",
            content = @Content(schema = @Schema(implementation = PostErrorResponse.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DraftResponse create(@RequestBody DraftRequest request) {
        return draftService.create(request);
    }

    @Operation(summary = "초안 한 편", description = "초안의 전체 내용을 읽는다. 고치기 전에 먼저 읽는다.")
    @ApiResponse(responseCode = "200", description = "초안 한 편")
    @ApiResponse(
            responseCode = "404",
            description = "없는 글이거나 게시된 글이다. code는 DRAFT_NOT_FOUND다. 게시된 글은 이 API로 읽을 수 없다.",
            content = @Content(schema = @Schema(implementation = PostErrorResponse.class)))
    @GetMapping("/{id}")
    public DraftResponse get(@Parameter(description = "글의 id", example = "42") @PathVariable long id) {
        return draftService.getDraft(id);
    }

    @Operation(
            summary = "초안 고치기",
            description = "제목, 슬러그, 요약, 본문, 태그를 통째로 바꾼다. 보내지 않은 칸은 비워진다(제목은 꼭 보내야 한다). "
                    + "일부만 고칠 때도 GET으로 읽은 값에서 고칠 칸만 바꿔 다섯 칸을 모두 보낸다. 상태는 바뀌지 않는다.")
    @ApiResponse(responseCode = "200", description = "고친 뒤의 초안")
    @ApiResponse(
            responseCode = "400",
            description = "입력 규칙을 어겼다. code는 INVALID_INPUT이고 field에 어긴 칸의 이름이 있다.",
            content = @Content(schema = @Schema(implementation = PostErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "없는 글이거나 게시된 글이다. code는 DRAFT_NOT_FOUND다. 게시된 글은 이 API로 고칠 수 없다. 고치려면 "
                    + "관리자가 관리자 화면에서 고치거나, 게시를 취소해 초안으로 되돌린 뒤에 이 API를 쓴다.",
            content = @Content(schema = @Schema(implementation = PostErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "다른 글이 같은 슬러그를 쓰고 있다. code는 SLUG_DUPLICATED다.",
            content = @Content(schema = @Schema(implementation = PostErrorResponse.class)))
    @PutMapping("/{id}")
    public DraftResponse update(
            @Parameter(description = "글의 id", example = "42") @PathVariable long id,
            @RequestBody DraftRequest request) {
        return draftService.update(id, request);
    }
}
