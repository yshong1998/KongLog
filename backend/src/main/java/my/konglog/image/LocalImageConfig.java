package my.konglog.image;

import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 로컬 폴더에 저장한 이미지를 {@code /local-images/} 주소로 보여 준다. 로컬 개발용이다.
 *
 * <p>로컬 폴더가 정해져 있을 때만 이 주소가 생긴다. 배포 환경에는 없다.
 */
@Configuration
@ConditionalOnProperty("konglog.image.local-dir")
@RequiredArgsConstructor
public class LocalImageConfig implements WebMvcConfigurer {

    private final ImageProperties properties;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 주소가 /로 끝나야 폴더로 본다. 폴더가 아직 없으면 자바가 /를 붙이지 않아서 여기서 붙인다.
        String location = Path.of(properties.localDir()).toUri().toString();
        registry.addResourceHandler("/local-images/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}
