package my.konglog.image;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 받는 이미지의 종류.
 *
 * <p>SVG는 일부러 넣지 않았다. 파일 안에 스크립트를 넣을 수 있다.
 */
@Getter
@RequiredArgsConstructor
enum ImageType {
    PNG("png", "image/png"),
    JPEG("jpg", "image/jpeg"),
    WEBP("webp", "image/webp"),
    GIF("gif", "image/gif");

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    /** 저장할 파일 이름의 확장자. */
    private final String extension;

    private final String contentType;

    /**
     * 파일의 맨 앞부분을 보고 종류를 알아낸다. 파일 이름과, 보낸 쪽이 적은 종류는 믿지 않는다.
     *
     * @return 받지 않는 종류면 비어 있다
     */
    static Optional<ImageType> detect(byte[] data) {
        if (startsWith(data, 0, PNG_SIGNATURE)) {
            return Optional.of(PNG);
        }
        if (startsWith(data, 0, JPEG_SIGNATURE)) {
            return Optional.of(JPEG);
        }
        if (startsWith(data, 0, ascii("RIFF")) && startsWith(data, 8, ascii("WEBP"))) {
            return Optional.of(WEBP);
        }
        if (startsWith(data, 0, ascii("GIF87a")) || startsWith(data, 0, ascii("GIF89a"))) {
            return Optional.of(GIF);
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] data, int offset, byte[] expected) {
        int end = offset + expected.length;
        return data.length >= end && Arrays.equals(data, offset, end, expected, 0, expected.length);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }
}
