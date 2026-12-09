package my.konglog.tag;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 화면이 태그를 읽는 API. 관리자만 부를 수 있다. 권한은 SecurityConfig가 주소(/api/admin/)로 막는다. */
@RestController
@RequestMapping("/api/admin/tags")
@RequiredArgsConstructor
public class AdminTagController {

    private final AdminTagService adminTagService;

    /** 전체 태그. 초안에만 붙은 태그도 나온다. 에디터가 태그를 추천할 때 쓴다. */
    @GetMapping
    public AdminTagListResponse list() {
        return adminTagService.getAllTagNames();
    }
}
