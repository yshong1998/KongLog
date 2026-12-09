package my.konglog.tag;

/** 받은 태그 이름이 이름 규칙에 맞지 않을 때 던진다. 설명에는 어긴 규칙이 담긴다. */
public class InvalidTagNameException extends RuntimeException {

    InvalidTagNameException(String message) {
        super(message);
    }
}
