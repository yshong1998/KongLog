package my.konglog.auth;

/**
 * 로그인 요청.
 *
 * @param email 이메일. 대소문자는 구분하지 않고, 앞뒤 공백은 지운다
 * @param password 비밀번호
 */
public record LoginRequest(String email, String password) {

    /**
     * 이메일과 비밀번호가 모두 들어 있는지.
     *
     * <p>이메일에 제어 문자(줄바꿈, null 글자 등)가 있어도 채워지지 않은 것으로 본다. null 글자는 DB가 받지 못해
     * 그대로 넘기면 500이 난다.
     */
    boolean isFilled() {
        return email != null
                && !email.isBlank()
                && email.chars().noneMatch(Character::isISOControl)
                && password != null
                && !password.isEmpty();
    }
}
