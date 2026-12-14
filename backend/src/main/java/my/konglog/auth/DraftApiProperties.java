package my.konglog.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 초안 API 설정값.
 *
 * @param token 초안 API를 부를 때 요청 헤더에 넣는 토큰. 앞뒤 공백은 지운다. 비어 있으면 초안 API의 모든 요청을
 *     거부한다. {@value #MIN_TOKEN_LENGTH}자보다 짧아도 쓰지 않고 모든 요청을 거부한다
 */
@ConfigurationProperties("konglog.draft-api")
public record DraftApiProperties(String token) {

    /**
     * 토큰의 최소 길이. 이보다 짧은 토큰은 쓰지 않는다.
     *
     * <p>초안 API에는 틀린 횟수를 세어 막는 장치가 없다. 짧은 토큰은 여러 번 넣어 보는 것으로 맞힐 수 있다.
     */
    static final int MIN_TOKEN_LENGTH = 32;

    public DraftApiProperties {
        token = token == null ? "" : token.strip();
    }

    /** 토큰을 넣었는지. 길이가 모자란 토큰도 넣은 것으로 본다. */
    boolean hasToken() {
        return !token.isEmpty();
    }

    /** 요청과 비교할 수 있는 토큰인지. 토큰이 있고 길이가 충분할 때만 참이다. */
    boolean usable() {
        return token.length() >= MIN_TOKEN_LENGTH;
    }
}
