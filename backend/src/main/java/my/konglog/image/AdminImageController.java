package my.konglog.image;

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
 * 관리자가 글에 넣을 이미지를 올리는 API.
 *
 * <p>관리자만 부를 수 있다. 권한은 SecurityConfig가 주소(/api/admin/)로 막는다. 다른 관리자 API처럼 CSRF 토큰도 있어야
 * 한다.
 */
@RestController
@RequestMapping("/api/admin/images")
@RequiredArgsConstructor
public class AdminImageController {

    private final ImageService imageService;

    /** 이미지 하나를 올린다. multipart/form-data 형식의 file 칸으로 받는다. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageResponse upload(@RequestParam MultipartFile file) {
        return imageService.upload(file);
    }
}
