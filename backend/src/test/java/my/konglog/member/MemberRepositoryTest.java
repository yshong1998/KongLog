package my.konglog.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 테이블의 규칙과 이메일로 회원을 찾는 조회를 확인한다.
 *
 * <p>회원은 코드로 만들 수 없어서(관리자 계정은 DB에 직접 넣는다) 테스트도 SQL로 넣는다.
 * 테스트마다 트랜잭션을 되돌리므로 DB에 데이터가 남지 않는다.
 */
@SpringBootTest
@Transactional
class MemberRepositoryTest {

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 이메일로_회원을_찾는다() {
        insert("Hong@Example.com", true);

        Member member = memberRepository.findByEmail("Hong@Example.com").orElseThrow();

        assertThat(member.getId()).isNotNull();
        // 이메일은 넣은 표기 그대로 저장된다
        assertThat(member.getEmail()).isEqualTo("Hong@Example.com");
        assertThat(member.getPasswordHash()).isEqualTo("{bcrypt}hash");
        assertThat(member.isAdmin()).isTrue();
        assertThat(member.getCreatedAt()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"hong@example.com", "HONG@EXAMPLE.COM", "hOnG@eXaMpLe.CoM"})
    void 대소문자가_다른_이메일로도_같은_회원을_찾는다(String email) {
        insert("Hong@Example.com", false);

        assertThat(memberRepository.findByEmail(email))
                .get()
                .extracting(Member::getEmail)
                .isEqualTo("Hong@Example.com");
    }

    @Test
    void 없는_이메일로_찾으면_비어_있다() {
        insert("hong@example.com", false);

        assertThat(memberRepository.findByEmail("other@example.com")).isEmpty();
        // 일부만 같은 이메일은 다른 이메일이다
        assertThat(memberRepository.findByEmail("hong@example.co")).isEmpty();
        assertThat(memberRepository.findByEmail("%@example.com")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"hong@example.com", "Hong@Example.com", "HONG@EXAMPLE.COM"})
    void 대소문자만_다른_이메일로는_계정을_하나_더_만들_수_없다(String email) {
        insert("hong@example.com", false);

        assertThatThrownBy(() -> insert(email, false)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {" hong@example.com", "hong@example.com ", ""})
    void 앞뒤에_공백이_있거나_빈_이메일은_넣을_수_없다(String email) {
        assertThatThrownBy(() -> insert(email, false)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "hong@example.com\n",
                "hong@example.com\r\n",
                "hong@example.com\t",
                "\thong@example.com",
                "hong\n@example.com",
                "hong@example.com\u007f",
                "hong@example.com\u0085"
            })
    void 탭이나_줄바꿈_같은_제어_문자가_있는_이메일은_넣을_수_없다(String email) {
        assertThatThrownBy(() -> insert(email, false)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 관리자_여부를_적지_않고_넣으면_관리자가_아니다() {
        jdbcTemplate.update("insert into member (email, password_hash) values ('hong@example.com', '{bcrypt}hash')");

        assertThat(memberRepository.findByEmail("hong@example.com").orElseThrow().isAdmin())
                .isFalse();
    }

    private void insert(String email, boolean admin) {
        jdbcTemplate.update(
                "insert into member (email, password_hash, is_admin) values (?, '{bcrypt}hash', ?)", email, admin);
    }
}
