package my.konglog.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 문서의 머리말과 인증 방법. 문서는 springdoc-openapi가 컨트롤러를 읽어 자동으로 만든다.
 *
 * <p>문서에는 초안 API만 나온다. 어느 주소를 문서에 넣을지와 문서의 주소는 application.yaml의 springdoc 설정에
 * 있다. 문서(JSON)는 {@code /api/docs}에서 로그인 없이 볼 수 있다.
 */
@Configuration
public class ApiDocsConfig {

    /** 문서에서 인증 방법을 가리키는 이름. */
    private static final String TOKEN_SCHEME = "draftToken";

    @Bean
    OpenAPI apiDocs() {
        return new OpenAPI()
                .info(new Info()
                        .title("KongLog 초안 API")
                        .version("1")
                        .description(
                                """
                                KongLog 블로그에 글을 초안으로 올리고 다듬는 API다. 개발 작업을 하던 AI가 쓴다.

                                **쓰는 순서**

                                1. `POST /api/drafts`로 초안을 만든다. 응답의 `id`를 기억한다.
                                2. 다듬을 때는 `GET /api/drafts/{id}`로 읽고, 고친 내용 전체를 `PUT /api/drafts/{id}`로 보낸다.
                                3. 이미지를 넣으려면 `POST /api/drafts/images`로 올리고, 응답의 `url`을 본문에 `![설명](주소)`로 넣는다.
                                4. 공개는 관리자가 관리자 화면에서 한다. 이 API로는 게시도 삭제도 할 수 없다.

                                **인증**

                                모든 요청에 `Authorization: Bearer <토큰>` 헤더를 넣는다. 토큰은 블로그 주인에게 받는다. \
                                토큰이 없거나 틀리면 401이다. 쿠키는 쓰지 않는다.

                                **규칙**

                                - 초안 상태인 글만 다룬다. 관리자가 게시한 글은 이 API에서 없는 글과 같다(404, `DRAFT_NOT_FOUND`).
                                - 요청과 응답은 JSON이고 글자는 UTF-8이다. 요청에 `Content-Type: application/json`을 넣는다. \
                                이미지를 올릴 때만 `multipart/form-data`로 보낸다.
                                - 본문(`content`)은 마크다운 원문이다.
                                - 요청에 `status` 같은 다른 칸을 넣어도 읽지 않는다. 상태는 바뀌지 않는다.
                                - 오류 응답에는 종류를 알려 주는 `code`와 설명 `message`가 있다: `INVALID_INPUT`(400), \
                                `DRAFT_NOT_FOUND`(404), `SLUG_DUPLICATED`(409). 이미지를 올릴 때의 종류는 그 주소의 설명에 있다.
                                """))
                // 문서를 본 주소를 기준으로 부른다. 서버는 프록시 뒤에 있어서 자기 주소를 바깥 주소와 다르게 알 수 있다.
                .servers(List.of(new Server().url("/").description("이 문서를 받은 서버")))
                .components(new Components()
                        .addSecuritySchemes(
                                TOKEN_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .description("요청 헤더에 `Authorization: Bearer <토큰>`을 넣는다. 토큰은 서버 설정값에 둔 "
                                                + "하나뿐이고, 블로그 주인에게 받는다.")))
                .addSecurityItem(new SecurityRequirement().addList(TOKEN_SCHEME));
    }
}
