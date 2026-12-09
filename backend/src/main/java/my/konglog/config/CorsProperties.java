package my.konglog.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * CORS 설정값. CORS는 브라우저가 다른 주소의 API를 부를 수 있게 서버가 허락해 주는 설정이다.
 *
 * @param allowedOrigins 다른 주소의 화면이 브라우저에서 API를 부르도록 허락할 주소들(예: {@code
 *     http://localhost:3000}). 비어 있으면 허락하는 응답 헤더를 붙이지 않는다. 요청을 막지는 않는다. 값이 있을
 *     때의 동작은 {@link CorsConfig}에 있다
 */
@ConfigurationProperties("konglog.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        // 값이 비어 있으면 "허락할 주소가 없음"이다. 빈 글자는 주소로 치지 않는다.
        allowedOrigins = allowedOrigins == null
                ? List.of()
                : allowedOrigins.stream().map(String::strip).filter(origin -> !origin.isEmpty()).toList();
    }
}
