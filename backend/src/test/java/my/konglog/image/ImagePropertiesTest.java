package my.konglog.image;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 이미지 설정값이 비어 있거나 일부만 있을 때를 확인한다. */
class ImagePropertiesTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void 이미지_주소의_앞부분이_비어_있으면_우리_도메인을_쓴다(String baseUrl) {
        assertThat(new ImageProperties(baseUrl, null, null).baseUrl()).isEqualTo("https://images.konglog.my");
    }

    @Test
    void 이미지_주소의_앞부분은_끝의_빗금을_지운다() {
        assertThat(new ImageProperties("https://images.example.com//", null, null).baseUrl())
                .isEqualTo("https://images.example.com");
    }

    @Test
    void S3_설정값은_네_값이_모두_있어야_쓴다() {
        assertThat(new ImageProperties.S3("bucket", "region", "access", "secret", null).usable()).isTrue();
        assertThat(new ImageProperties.S3("bucket", "region", "access", " ", null).usable()).isFalse();
        assertThat(new ImageProperties.S3("", "region", "", "secret", null).missing())
                .containsExactly("IMAGE_S3_BUCKET", "IMAGE_S3_ACCESS_KEY");
    }

    @Test
    void 접속_키는_글자로_바꿔도_나오지_않는다() {
        ImageProperties properties = new ImageProperties(
                null, null, new ImageProperties.S3("bucket-name", "region", "access-value", "secret-value", null));

        assertThat(properties.toString())
                .doesNotContain("secret-value")
                .doesNotContain("access-value")
                .doesNotContain("bucket-name");
    }
}
