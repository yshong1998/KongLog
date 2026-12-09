package my.konglog.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원. 지금은 로그인할 때 읽기만 한다.
 *
 * <p>만들거나 바꾸는 메서드를 일부러 두지 않았다. 가입은 4단계에서 만들고, 관리자 계정은 DB에 직접 넣는다
 * (방법은 README에 있다). 그래서 코드 어디에서도 회원을 만들거나 관리자 권한을 줄 수 없다.
 *
 * <p>이메일은 대소문자를 구분하지 않고 같은지 비교한다. 이 규칙은 DB의 색인(uq_member_email_lower)이 지킨다.
 */
@Entity
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 쓰는 기본 생성자
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 로그인 아이디. 처음 넣은 표기 그대로다. */
    private String email;

    /** 비밀번호를 복원할 수 없게 바꾼 값(해시). API 응답에 넣지 않는다. */
    private String passwordHash;

    @Column(name = "is_admin")
    private boolean admin;

    private Instant createdAt;
}
