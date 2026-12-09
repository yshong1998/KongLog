package my.konglog.post;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 같은 요청이 동시에 여럿 올 때(저장 버튼을 빠르게 여러 번 누른 경우)를 확인한다.
 *
 * <p>요청마다 다른 스레드와 다른 트랜잭션에서 돌아야 해서, 테스트의 트랜잭션을 되돌리는 방법을 쓸 수 없다. 넣은
 * 글은 테스트가 끝날 때 직접 지운다. 제목이 {@code 동시 요청 테스트}로 시작하는 글만 만들고 지운다.
 */
@SpringBootTest
class AdminPostConcurrencyTest {

    private static final String TITLE = "동시 요청 테스트";

    private static final int REQUESTS = 4;

    @Autowired
    AdminPostService adminPostService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from post where title like ?", TITLE + "%");
    }

    @Test
    void 같은_슬러그로_동시에_만들면_하나만_만들어지고_나머지는_슬러그가_겹친다는_오류다() throws Exception {
        List<String> outcomes = atOnce(i -> adminPostService
                .create(request(TITLE + " " + i, "concurrent-create", "본문", null))
                .slug());

        assertThat(outcomes).containsOnlyOnce("concurrent-create");
        assertThat(outcomes).filteredOn(outcome -> !outcome.equals("concurrent-create")).containsOnly("SLUG_DUPLICATED");
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from post where slug = 'concurrent-create'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void 같은_버전으로_동시에_고치면_하나만_저장되고_나머지는_버전이_다르다는_오류다() throws Exception {
        AdminPostResponse created = adminPostService.create(request(TITLE, "concurrent-update", "처음 본문", null));

        List<String> outcomes = atOnce(i -> adminPostService
                .update(created.id(), request(TITLE, "concurrent-update", "본문 " + i, created.version()), false)
                .content());

        assertThat(outcomes).filteredOn(outcome -> outcome.startsWith("본문 ")).hasSize(1);
        assertThat(outcomes).filteredOn(outcome -> !outcome.startsWith("본문 ")).containsOnly("VERSION_CONFLICT");
        // 저장된 것은 성공했다고 답한 그 요청의 본문이다.
        AdminPostResponse saved = adminPostService.getPost(created.id());
        assertThat(outcomes).contains(saved.content());
        assertThat(saved.version()).isNotEqualTo(created.version());
    }

    private static AdminPostRequest request(String title, String slug, String content, Long version) {
        return new AdminPostRequest(title, slug, "요약", content, List.of(), version);
    }

    /**
     * 같은 일을 여러 스레드에서 한꺼번에 시작한다.
     *
     * @return 스레드마다의 결과. 성공하면 action이 돌려준 값, 글 API의 오류면 그 code다. 다른 오류는 테스트를 실패시킨다
     */
    private static List<String> atOnce(IndexedAction action) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(REQUESTS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> running = new ArrayList<>();
            for (int i = 0; i < REQUESTS; i++) {
                int index = i;
                Callable<String> task = () -> {
                    start.await();
                    try {
                        return action.run(index);
                    } catch (PostApiException e) {
                        return e.getCode();
                    }
                };
                running.add(executor.submit(task));
            }
            start.countDown();

            List<String> outcomes = new ArrayList<>();
            for (Future<String> each : running) {
                outcomes.add(each.get());
            }
            return outcomes;
        } finally {
            executor.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface IndexedAction {
        String run(int index);
    }
}
