package my.konglog.auth;

import java.util.List;
import lombok.RequiredArgsConstructor;
import my.konglog.member.Member;
import my.konglog.member.MemberRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인할 때 이메일로 회원을 찾아 Spring Security에 건넨다.
 *
 * <p>관리자 여부는 로그인하는 순간의 값이 세션에 담긴다. DB에서 관리자 여부를 바꿔도 이미 로그인한 세션에는
 * 반영되지 않는다. 다시 로그인해야 한다.
 */
@Service
@RequiredArgsConstructor
class MemberUserDetailsService implements UserDetailsService {

    private final MemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        Member member =
                memberRepository.findByEmail(email).orElseThrow(() -> new UsernameNotFoundException("회원이 없다"));
        // 세션에는 Spring의 User를 그대로 담는다. 직접 만든 클래스를 담으면, 그 클래스를 고쳐서 배포했을 때
        // 저장돼 있던 세션을 읽지 못할 수 있다.
        return new User(member.getEmail(), member.getPasswordHash(), authorities(member));
    }

    private List<SimpleGrantedAuthority> authorities(Member member) {
        return member.isAdmin()
                ? List.of(new SimpleGrantedAuthority("ROLE_" + SecurityConfig.ADMIN_ROLE))
                : List.of();
    }
}
