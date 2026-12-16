package my.konglog.image;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 올린 이미지.
 *
 * @param url 본문에 넣을 이미지 주소
 */
@Schema(description = "올린 이미지")
public record ImageResponse(
        @Schema(
                        description = "이미지 주소. 본문에 마크다운 이미지로 넣는다: `![설명](주소)`",
                        example = "https://images.konglog.my/3f0c2a52-9a0e-4c0e-8a39-0d8f5b1f7c11.png")
                String url) {}
