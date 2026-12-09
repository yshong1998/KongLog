package my.konglog.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 로그인, 내 정보, CSRF 토큰 API.
 *
 * <p>로그아웃({@code POST /api/auth/logout})은 여기에 없다. Spring Security가 처리하고, 설정은
 * {@link SecurityConfig}에 있다.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;

    /** 로그인에 성공한 직후 세션에 하는 일. 세션 번호를 새로 바꾸고, 로그인 전에 받은 CSRF 토큰을 버린다. */
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;

    /** 로그인한 사람의 정보를 세션에 저장한다. 다음 요청부터 Spring Security가 세션에서 읽는다. */
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    /** CSRF 토큰을 두는 곳. 로그인에 성공하면 새 토큰을 만들어 여기에 넣는다. */
    private final CsrfTokenRepository csrfTokenRepository;

    public AuthController(AuthenticationManager authenticationManager, CsrfTokenRepository csrfTokenRepository) {
        this.authenticationManager = authenticationManager;
        this.csrfTokenRepository = csrfTokenRepository;
        this.sessionAuthenticationStrategy = new CompositeSessionAuthenticationStrategy(List.of(
                // 로그인 전에 쓰던 세션 번호를 계속 쓰면, 그 번호를 미리 알고 있던 사람이 로그인된 세션을 쓸 수 있다.
                new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrfTokenRepository)));
    }

    /**
     * 로그인. 성공하면 세션 쿠키를 내려준다.
     *
     * <p>없는 이메일과 틀린 비밀번호는 똑같은 401이다. 응답으로 어떤 이메일이 가입돼 있는지 알 수 없어야 한다.
     */
    @PostMapping("/login")
    public MeResponse login(
            @RequestBody LoginRequest login, HttpServletRequest request, HttpServletResponse response) {
        if (!login.isFilled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email과 password를 모두 넣어야 한다");
        }
        Authentication authentication = authenticate(login);

        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        // 새 CSRF 토큰을 여기서 바로 만들어 세션에 넣는다. 토큰이 없는 채로 두면, 로그인 직후 동시에 온 요청들이
        // 저마다 토큰을 만들어 세션에 넣으려다 하나만 성공하고 나머지는 500이 된다.
        csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        return MeResponse.from(authentication);
    }

    /** 로그인한 회원의 이메일과 관리자 여부. 로그인하지 않았으면 401이다({@link SecurityConfig}가 막는다). */
    @GetMapping("/me")
    public MeResponse me(Authentication authentication) {
        return MeResponse.from(authentication);
    }

    /**
     * CSRF 토큰. 내용을 바꾸는 요청을 보내기 전에 받아서, {@code headerName}에 적힌 이름의 요청 헤더에 넣어 보낸다.
     *
     * <p>토큰은 세션에 묶여 있다. 세션이 없으면 이 요청이 세션을 만들고 세션 쿠키를 내려준다. 로그인하거나
     * 로그아웃하면 앞서 받은 토큰은 쓸 수 없으니 다시 받아야 한다.
     */
    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) {
        return new CsrfResponse(csrfToken.getHeaderName(), csrfToken.getToken());
    }

    private Authentication authenticate(LoginRequest login) {
        try {
            return authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(login.email().strip(), login.password()));
        } catch (AuthenticationException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않다", e);
        }
    }
}
