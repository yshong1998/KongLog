package my.konglog.image;

import static my.konglog.image.TestImages.SECRET;
import static my.konglog.image.TestImages.ascii;
import static my.konglog.image.TestImages.join;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import my.konglog.image.ImageMetadataCleaner.BrokenImageException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 이미지의 부가 정보가 지워지고 그림은 그대로인지 확인한다. */
class ImageMetadataCleanerTest {

    /** 방향만 든 EXIF의 길이. 위치가 남아 있으면 이보다 길다. */
    private static final int ORIENTATION_ONLY_LENGTH = 26;

    // ---------- JPEG ----------

    @Test
    void JPEG의_위치와_설명_글이_지워진다() throws Exception {
        byte[] photo = TestImages.jpegFromPhone(6);
        assertThat(text(photo)).contains(SECRET);

        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, photo);

        assertThat(text(cleaned)).doesNotContain(SECRET).doesNotContain("xap").doesNotContain("MPF");
        // 위치 목록을 가리키는 번호(0x8825)도 없다
        assertThat(exifOfJpeg(cleaned)).hasSize(ORIENTATION_ONLY_LENGTH);
    }

    @Test
    void JPEG의_그림은_한_점도_바뀌지_않는다() throws Exception {
        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, TestImages.jpegFromPhone(6));

        assertSamePixels(cleaned, TestImages.jpeg());
    }

    @Test
    void 여러_번에_나눠_그리는_JPEG도_그림이_바뀌지_않는다() throws Exception {
        // 처음에는 흐리게, 점점 또렷하게 보이는 방식(progressive)이다. 그림 데이터가 여러 조각으로 나뉘어 있다.
        byte[] progressive = progressiveJpeg();

        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, progressive);

        assertSamePixels(cleaned, progressive);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 6, 8})
    void JPEG의_방향은_남는다(int orientation) throws Exception {
        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, TestImages.jpegFromPhone(orientation));

        assertThat(orientationIn(exifOfJpeg(cleaned))).isEqualTo(orientation);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 9, 255})
    void 돌릴_필요가_없거나_잘못된_방향이면_EXIF를_통째로_지운다(int orientation) throws Exception {
        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, TestImages.jpegFromPhone(orientation));

        assertThat(text(cleaned)).doesNotContain("Exif");
    }

    @Test
    void JPEG의_색_정보는_남는다() throws Exception {
        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, TestImages.jpegFromPhone(1));

        assertThat(text(cleaned)).contains("ICC_PROFILE\0color-profile");
    }

    @Test
    void EXIF가_깨져_있어도_그림은_받는다() throws Exception {
        byte[] jpeg = TestImages.jpeg();
        // 목록이 파일 밖에 있다고 적힌 EXIF
        byte[] brokenExif = join(ascii("Exif\0\0II"), new byte[] {42, 0, -1, -1, -1, 127});
        byte[] photo = join(
                Arrays.copyOf(jpeg, 2),
                TestImages.jpegSegment(0xE1, brokenExif),
                Arrays.copyOfRange(jpeg, 2, jpeg.length));

        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.JPEG, photo);

        assertThat(text(cleaned)).doesNotContain("Exif");
        assertSamePixels(cleaned, jpeg);
    }

    // ---------- PNG ----------

    @Test
    void PNG의_위치와_설명_글이_지워지고_방향과_그림은_남는다() throws Exception {
        byte[] photo = TestImages.pngWithMetadata(6);
        assertThat(text(photo)).contains(SECRET);

        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.PNG, photo);

        assertThat(text(cleaned))
                .doesNotContain(SECRET)
                .doesNotContain("tEXt")
                .doesNotContain("iTXt")
                .doesNotContain("prVt");
        int exif = text(cleaned).indexOf("eXIf");
        assertThat(ByteBuffer.wrap(cleaned).getInt(exif - 4)).isEqualTo(ORIENTATION_ONLY_LENGTH);
        byte[] content = Arrays.copyOfRange(cleaned, exif + 4, exif + 4 + ORIENTATION_ONLY_LENGTH);
        assertThat(orientationIn(content)).isEqualTo(6);
        // 조각 끝의 검사값까지 맞아야 한다. 틀리면 그 조각을 읽지 않거나 파일을 열지 않는 프로그램이 있다.
        assertThat(Arrays.copyOfRange(cleaned, exif - 4, exif + 8 + ORIENTATION_ONLY_LENGTH))
                .isEqualTo(TestImages.pngChunk("eXIf", content));
        assertSamePixels(cleaned, TestImages.png());
    }

    @Test
    void 부가_정보가_없는_PNG는_그대로다() throws Exception {
        byte[] png = TestImages.png();

        assertThat(ImageMetadataCleaner.clean(ImageType.PNG, png)).isEqualTo(png);
    }

    // ---------- WebP ----------

    @Test
    void WebP의_위치가_지워지고_방향은_남는다() throws Exception {
        byte[] photo = TestImages.webpWithMetadata(6);
        assertThat(text(photo)).contains(SECRET);

        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.WEBP, photo);

        assertThat(text(cleaned)).doesNotContain(SECRET).doesNotContain("XMP ");
        ByteBuffer buffer = ByteBuffer.wrap(cleaned).order(ByteOrder.LITTLE_ENDIAN);
        // 파일 머리에 적힌 길이가 줄어든 길이와 맞는다
        assertThat(buffer.getInt(4)).isEqualTo(cleaned.length - 8);
        // EXIF는 있고 XMP는 없다고 적혀 있다
        assertThat(cleaned[20]).isEqualTo((byte) 0x08);
        int exif = text(cleaned).indexOf("EXIF");
        assertThat(buffer.getInt(exif + 4)).isEqualTo(ORIENTATION_ONLY_LENGTH);
        assertThat(orientationIn(Arrays.copyOfRange(cleaned, exif + 8, exif + 8 + ORIENTATION_ONLY_LENGTH)))
                .isEqualTo(6);
        // 그림 조각은 그대로다
        byte[] image = Arrays.copyOfRange(TestImages.webp(), 12, TestImages.webp().length);
        assertThat(text(cleaned)).contains(text(image));
    }

    @Test
    void 방향이_없는_WebP는_EXIF가_있다는_표시도_지운다() throws Exception {
        byte[] cleaned = ImageMetadataCleaner.clean(ImageType.WEBP, TestImages.webpWithMetadata(1));

        assertThat(text(cleaned)).doesNotContain("EXIF");
        assertThat(cleaned[20]).isZero();
    }

    @Test
    void 부가_정보가_없는_WebP는_그대로다() throws Exception {
        assertThat(ImageMetadataCleaner.clean(ImageType.WEBP, TestImages.webp())).isEqualTo(TestImages.webp());
    }

    // ---------- 깨진 파일 ----------

    @ParameterizedTest
    @EnumSource(
            value = ImageType.class,
            names = {"PNG", "JPEG", "WEBP"})
    void 앞부분만_이미지인_파일은_받지_않는다(ImageType type) {
        byte[] image =
                switch (type) {
                    case PNG -> TestImages.png();
                    case JPEG -> TestImages.jpeg();
                    default -> TestImages.webp();
                };
        byte[] fake = join(Arrays.copyOf(image, 12), ascii("<html><script>alert(1)</script></html>"));

        assertThatThrownBy(() -> ImageMetadataCleaner.clean(type, fake)).isInstanceOf(BrokenImageException.class);
    }

    @ParameterizedTest
    @EnumSource(
            value = ImageType.class,
            names = {"PNG", "JPEG", "WEBP"})
    void 어디에서_잘린_파일이든_정해_둔_예외만_난다(ImageType type) {
        byte[] image =
                switch (type) {
                    case PNG -> TestImages.pngWithMetadata(6);
                    case JPEG -> TestImages.jpegFromPhone(6);
                    default -> TestImages.webpWithMetadata(6);
                };

        for (int length = 12; length < image.length; length++) {
            byte[] cut = Arrays.copyOf(image, length);
            try {
                assertThat(text(ImageMetadataCleaner.clean(type, cut))).doesNotContain(SECRET);
            } catch (BrokenImageException expected) {
                // 받지 않는 것도 맞는 결과다. 다른 예외가 나면 500이 되므로 여기서 잡지 않는다.
            }
        }
    }

    // ---------- 도우미 ----------

    private static String text(byte[] data) {
        return new String(data, StandardCharsets.ISO_8859_1);
    }

    private static byte[] exifOfJpeg(byte[] jpeg) {
        int start = text(jpeg).indexOf("Exif\0\0");
        assertThat(start).isPositive();
        int length = ByteBuffer.wrap(jpeg).getShort(start - 2);
        return Arrays.copyOfRange(jpeg, start + 6, start - 2 + length);
    }

    /** 지운 뒤의 EXIF에는 항목이 방향 하나뿐이다. */
    private static int orientationIn(byte[] exif) {
        ByteBuffer buffer = ByteBuffer.wrap(exif);
        assertThat(buffer.getShort(8)).isEqualTo((short) 1);
        assertThat(buffer.getShort(10)).isEqualTo((short) 0x0112);
        return buffer.getShort(18);
    }

    private static void assertSamePixels(byte[] actual, byte[] expected) throws Exception {
        // 자바의 JPEG 읽기는 시험용 색 정보(ICC)를 읽다가 실패할 수 있다. 색 정보만 빼고 그림을 비교한다.
        assertThat(pixels(withoutColorProfile(actual))).isEqualTo(pixels(expected));
    }

    private static byte[] withoutColorProfile(byte[] data) {
        byte[] profile = TestImages.jpegSegment(0xE2, ascii("ICC_PROFILE\0color-profile"));
        int start = text(data).indexOf(text(profile));
        return start < 0
                ? data
                : join(Arrays.copyOf(data, start), Arrays.copyOfRange(data, start + profile.length, data.length));
    }

    private static List<Integer> pixels(byte[] data) throws Exception {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
        assertThat(image).isNotNull();
        List<Integer> pixels = new ArrayList<>();
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                pixels.add(image.getRGB(x, y));
            }
        }
        return pixels;
    }

    private static byte[] progressiveJpeg() throws Exception {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(TestImages.jpeg()));
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
