package my.konglog.image;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/**
 * 테스트에 쓰는 이미지를 만든다.
 *
 * <p>휴대폰 사진처럼 부가 정보가 든 파일도 만든다. 위치는 진짜 EXIF의 모양대로 넣는다. 지워졌는지 쉽게 찾을 수 있게
 * 부가 정보마다 {@link #SECRET}이라는 글자도 함께 넣는다.
 */
final class TestImages {

    /** 부가 정보에 넣어 두는 글자. 지운 파일에 이 글자가 남아 있으면 안 된다. */
    static final String SECRET = "SECRET-PLACE";

    private TestImages() {}

    static byte[] jpeg() {
        return encode("jpg");
    }

    static byte[] png() {
        return encode("png");
    }

    static byte[] gif() {
        return encode("gif");
    }

    /** 자바에는 WebP를 만드는 기능이 없어서 1x1 크기의 진짜 파일을 글자로 옮겨 두었다. */
    static byte[] webp() {
        return Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA");
    }

    /** 휴대폰 사진처럼 위치, 방향, XMP, 설명 글이 들어 있고, 그림이 끝난 뒤에 다른 사진이 붙어 있는 JPEG. */
    static byte[] jpegFromPhone(int orientation) {
        byte[] jpeg = jpeg();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.writeBytes(jpegSegment(0xE1, join(ascii("Exif\0\0"), exif(orientation))));
        out.writeBytes(jpegSegment(0xE1, ascii("http://ns.adobe.com/xap/1.0/\0<x>" + SECRET + "</x>")));
        out.writeBytes(jpegSegment(0xE2, ascii("ICC_PROFILE\0" + "color-profile")));
        out.writeBytes(jpegSegment(0xE2, ascii("MPF\0" + SECRET)));
        out.writeBytes(jpegSegment(0xED, ascii("Photoshop 3.0\0" + SECRET)));
        out.writeBytes(jpegSegment(0xFE, ascii(SECRET)));
        out.write(jpeg, 2, jpeg.length - 2);
        out.writeBytes(jpeg);
        out.writeBytes(ascii(SECRET));
        return out.toByteArray();
    }

    static byte[] pngWithMetadata(int orientation) {
        byte[] png = png();
        // 파일 머리(8)와 IHDR 조각(25) 바로 뒤에 넣는다.
        int afterHeader = 33;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(png, 0, afterHeader);
        out.writeBytes(pngChunk("eXIf", exif(orientation)));
        out.writeBytes(pngChunk("tEXt", ascii("Comment\0" + SECRET)));
        out.writeBytes(pngChunk("iTXt", ascii("XML:com.adobe.xmp\0\0\0\0\0" + SECRET)));
        out.writeBytes(pngChunk("prVt", ascii(SECRET)));
        out.write(png, afterHeader, png.length - afterHeader);
        out.writeBytes(ascii(SECRET));
        return out.toByteArray();
    }

    static byte[] webpWithMetadata(int orientation) {
        byte[] webp = webp();
        // EXIF(0x08)와 XMP(0x04)가 있다는 표시와, 1x1 크기(1을 뺀 값이라 0)
        byte[] extended = new byte[10];
        extended[0] = 0x08 | 0x04;
        byte[] body = join(
                webpChunk("VP8X", extended),
                Arrays.copyOfRange(webp, 12, webp.length),
                webpChunk("EXIF", exif(orientation)),
                webpChunk("XMP ", ascii("<x>" + SECRET + "</x>")));
        byte[] header = ByteBuffer.allocate(12)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(ascii("RIFF"))
                .putInt(4 + body.length)
                .put(ascii("WEBP"))
                .array();
        return join(header, body, ascii(SECRET));
    }

    /**
     * 방향과 위치(위도 37도 33분, 북위)가 든 EXIF. 휴대폰이 흔히 쓰는 순서(리틀 엔디언)로 적는다.
     *
     * <p>사진의 목록에 방향과 "위치 목록이 있는 곳"이 있고, 위치 목록에 위도가 있다.
     */
    static byte[] exif(int orientation) {
        byte[] secret = ascii(SECRET);
        return ByteBuffer.allocate(92 + secret.length)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(ascii("II"))
                .putShort((short) 42)
                .putInt(8)
                // 8: 사진의 목록. 항목 두 개
                .putShort((short) 2)
                .put(exifEntry(0x0112, 3, 1, orientation))
                .put(exifEntry(0x8825, 4, 1, 38))
                .putInt(0)
                // 38: 위치 목록. 항목 두 개
                .putShort((short) 2)
                .put(exifEntry(0x0001, 2, 2, 'N'))
                .put(exifEntry(0x0002, 5, 3, 68))
                .putInt(0)
                // 68: 위도. 분수 세 개(도, 분, 초)
                .putInt(37)
                .putInt(1)
                .putInt(33)
                .putInt(1)
                .putInt(0)
                .putInt(1)
                .put(secret)
                .array();
    }

    private static byte[] exifEntry(int tag, int type, int count, int value) {
        return ByteBuffer.allocate(12)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) tag)
                .putShort((short) type)
                .putInt(count)
                .putInt(value)
                .array();
    }

    static byte[] jpegSegment(int marker, byte[] content) {
        return join(
                ByteBuffer.allocate(4)
                        .put((byte) 0xFF)
                        .put((byte) marker)
                        .putShort((short) (content.length + 2))
                        .array(),
                content);
    }

    static byte[] pngChunk(String name, byte[] content) {
        CRC32 crc = new CRC32();
        crc.update(ascii(name));
        crc.update(content);
        return ByteBuffer.allocate(12 + content.length)
                .putInt(content.length)
                .put(ascii(name))
                .put(content)
                .putInt((int) crc.getValue())
                .array();
    }

    private static byte[] webpChunk(String name, byte[] content) {
        return ByteBuffer.allocate(8 + content.length + (content.length & 1))
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(ascii(name))
                .putInt(content.length)
                .put(content)
                .array();
    }

    static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    /** 색이 서서히 바뀌는 그림. 한 가지 색이면 데이터가 너무 단순해서 잘못 자른 것을 알아채기 어렵다. */
    private static byte[] encode(String format) {
        BufferedImage image = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                image.setRGB(x, y, (x * 4) << 16 | (y * 5) << 8 | (x * y) % 256);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, format, out)) {
                throw new IllegalStateException(format);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }
}
