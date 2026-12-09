package my.konglog.auth;

import org.springframework.security.core.Authentication;

/**
 * 로그인한 회원.
 *
 * @param email 이메일. DB에 저장된 표기다
 * @param admin 관리자 여부
 */
public record MeResponse(String email, boolean admin) {

    static MeResponse from(Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + SecurityConfig.ADMIN_ROLE));
        return new MeResponse(authentication.getName(), admin);
    }
}
