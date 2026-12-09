package my.konglog.member;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /**
     * 이메일로 회원을 찾는다. 대소문자는 구분하지 않는다.
     *
     * <p>소문자로 바꾸는 일은 양쪽 모두 DB의 lower()가 한다. 자바에서 바꾸면 몇몇 글자에서 DB와 결과가 달라질 수 있다.
     */
    @Query("select m from Member m where lower(m.email) = lower(:email)")
    Optional<Member> findByEmail(@Param("email") String email);
}
