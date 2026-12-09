package my.konglog.auth;

/**
 * CSRF 토큰.
 *
 * @param headerName 토큰을 넣어 보낼 요청 헤더의 이름
 * @param token 토큰. 받을 때마다 값이 달라 보이지만, 같은 세션에서 받은 것은 모두 쓸 수 있다
 */
public record CsrfResponse(String headerName, String token) {}
