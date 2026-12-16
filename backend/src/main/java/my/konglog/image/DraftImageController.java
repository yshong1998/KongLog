package my.konglog.image;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 초안 API로 이미지를 올린다. 개발 작업을 하던 AI가 글에 넣을 이미지를 올릴 때 쓴다.
 *
 * <p>주소가 /api/drafts 아래라서 DraftApiSecurityConfig가 토큰으로 막는다. 하는 일은 관리자용과 같다.
 *
 * <p>이 클래스의 설명 글은 API 문서(/api/docs)에 그대로 나온다.
 */
@Tag(name = "이미지", description = "글에 넣을 이미지를 올린다. 올린 이미지의 목록을 보거나 지울 수는 없다.")
@RestController
@RequestMapping("/api/drafts/images")
@RequiredArgsConstructor
public class DraftImageController {

    private final ImageService imageService;

    @Operation(
            summary = "이미지 올리기",
            description = "이미지 하나를 올리고 주소를 받는다. 받은 주소를 본문에 `![설명](주소)`로 넣어 초안을 저장한다. PNG, "
                    + "JPEG, WebP, GIF만 10MB(10,485,760바이트) 이하로 받는다. SVG는 받지 않는다. 종류는 파일 이름이 아니라 "
                    + "내용으로 확인한다. 사진에 든 찍은 곳 같은 부가 정보는 지우고 저장한다(GIF는 지우지 않는다). 주소는 올릴 "
                    + "때마다 새로 만들어지고, 주소를 아는 사람은 누구나 이미지를 볼 수 있다.")
    @ApiResponse(responseCode = "201", description = "올린 이미지의 주소")
    @ApiResponse(
            responseCode = "400",
            description = "파일이 없거나 비어 있으면 code가 INVALID_INPUT이다. 받지 않는 종류이거나 깨진 파일이면 "
                    + "IMAGE_TYPE_NOT_ALLOWED다.",
            content = @Content(schema = @Schema(implementation = ImageErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "토큰이 없거나 틀리다. 서버에 토큰이 설정되어 있지 않을 때도 401이다.",
            content = @Content)
    @ApiResponse(
            responseCode = "413",
            description = "파일이 10MB를 넘는다. code는 IMAGE_TOO_LARGE다.",
            content = @Content(schema = @Schema(implementation = ImageErrorResponse.class)))
    @ApiResponse(
            responseCode = "502",
            description = "이미지를 저장하지 못했다. code는 IMAGE_UPLOAD_FAILED다. 잠시 뒤에 다시 해 본다.",
            content = @Content(schema = @Schema(implementation = ImageErrorResponse.class)))
    @ApiResponse(
            responseCode = "503",
            description = "서버에 이미지를 둘 곳이 설정되어 있지 않다. code는 IMAGE_STORAGE_NOT_CONFIGURED다. 다시 해 봐도 "
                    + "같으니 블로그 주인에게 알린다.",
            content = @Content(schema = @Schema(implementation = ImageErrorResponse.class)))
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageResponse upload(
            @Parameter(description = "이미지 파일 하나") @RequestParam MultipartFile file) {
        return imageService.upload(file);
    }
}
