package my.konglog.auth;

/**
 * 로그인 요청.
 *
 * @param email 이메일. 대소문자는 구분하지 않고, 앞뒤 공백은 지운다
 * @param password 비밀번호
 */
public record LoginRequest(String email, String password) {

    /**
     * 이메일의 앞뒤 공백(스페이스, 탭, 줄바꿈)을 지운다. 아래의 검사도, 회원을 찾는 일도 지운 값으로 한다.
     *
     * <p>검사보다 먼저 지워야 한다. 탭과 줄바꿈은 공백이면서 제어 문자라서, 검사를 먼저 하면 끝에 줄바꿈이 붙은
     * 이메일만 거절되고 스페이스가 붙은 이메일은 로그인된다.
     */
    public LoginRequest {
        email = email == null ? null : email.strip();
    }

    /**
     * 이메일과 비밀번호가 모두 들어 있는지.
     *
     * <p>앞뒤 공백을 지운 이메일에 제어 문자(줄바꿈, null 글자 등)가 남아 있어도 채워지지 않은 것으로 본다.
     * null 글자는 DB가 받지 못해 그대로 넘기면 500이 난다.
     */
    boolean isFilled() {
        return email != null
                && !email.isEmpty()
                && email.chars().noneMatch(Character::isISOControl)
                && password != null
                && !password.isEmpty();
    }
}
