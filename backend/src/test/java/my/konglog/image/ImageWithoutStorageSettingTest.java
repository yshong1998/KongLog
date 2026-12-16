package my.konglog.image;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** 서버에 S3 설정값이 없을 때를 확인한다. 설정을 따로 넣지 않은 기본 상태다. 앱은 뜨고 업로드만 거절한다. */
@SpringBootTest
class ImageWithoutStorageSettingTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void S3_설정값이_없으면_업로드는_503이다() throws Exception {
        mockMvc.perform(multipart("/api/admin/images")
                        .file(new MockMultipartFile("file", "photo.png", "image/png", TestImages.png()))
                        .with(user("admin@image-test.example").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("IMAGE_STORAGE_NOT_CONFIGURED"));
    }

    @Test
    void S3_설정값이_없어도_다른_API는_동작한다() throws Exception {
        mockMvc.perform(get("/api/posts")).andExpect(status().isOk());
        mockMvc.perform(get("/api/tags")).andExpect(status().isOk());
    }

    @Test
    void 로컬_이미지를_보여_주는_주소는_기본으로_없다() throws Exception {
        mockMvc.perform(get("/local-images/photo.png")).andExpect(status().isNotFound());
    }
}
