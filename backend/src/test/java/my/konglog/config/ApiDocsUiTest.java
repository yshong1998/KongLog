package my.konglog.config;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** API 문서를 브라우저로 보는 화면을 켰을 때를 확인한다. ./gradlew bootRun이 이 상태다. */
@SpringBootTest(properties = "springdoc.swagger-ui.enabled=true")
class ApiDocsUiTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void 화면_주소로_들어가면_로그인_없이_화면으로_보낸다() throws Exception {
        // 화면의 파일도 /api 아래에 있다. 배포 환경은 /api로 시작하는 주소만 이 서버로 보낸다.
        mockMvc.perform(get("/api/docs/ui"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/api/docs/swagger-ui/index.html"));
    }

    @Test
    void 화면의_파일을_로그인_없이_받을_수_있다() throws Exception {
        mockMvc.perform(get("/api/docs/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
