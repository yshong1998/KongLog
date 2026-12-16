package my.konglog.image;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * 이미지 파일에서 부가 정보를 지운다.
 *
 * <p>휴대폰으로 찍은 사진에는 찍은 곳의 위도와 경도가 들어 있을 수 있다. 그대로 올리면 이미지를 내려받은 사람이 볼 수
 * 있다. 그래서 그림을 보여 주는 데 필요한 부분만 남기고 나머지는 모두 버린다. 지울 것을 고르지 않고 남길 것을 고르는
 * 이유는, 모르는 부분에 무엇이 들어 있을지 알 수 없기 때문이다.
 *
 * <p>그림을 풀었다가 다시 저장하지 않는다. 파일을 이루는 조각 가운데 필요 없는 것만 빼므로 화질이 그대로다.
 *
 * <p>사진을 어느 방향으로 돌려 보여 줄지(Orientation)는 남긴다. 위치와 같은 자리(EXIF)에 들어 있어서 함께 지우면
 * 세로로 찍은 사진이 옆으로 누워 보인다. 색 정보(ICC 프로필)도 남긴다.
 *
 * <p>GIF는 그대로 둔다. 휴대폰이 사진을 저장하는 형식이 아니다.
 */
final class ImageMetadataCleaner {

    /** 그림을 보여 주는 데 쓰는 PNG 조각. 움직이는 PNG(acTL, fcTL, fdAT)를 포함한다. */
    private static final Set<String> PNG_KEEP = Set.of(
            "IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "cICP", "mDCV", "cLLI", "sBIT",
            "bKGD", "hIST", "pHYs", "sPLT", "acTL", "fcTL", "fdAT");

    /** 그림을 보여 주는 데 쓰는 WebP 조각. 움직이는 WebP(ANIM, ANMF)를 포함한다. */
    private static final Set<String> WEBP_KEEP = Set.of("VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP");

    private static final int PNG_SIGNATURE_LENGTH = 8;

    /** WebP의 VP8X 조각에는 파일에 어떤 조각이 있는지 적는 칸이 있다. 그 칸에서 EXIF와 XMP를 뜻하는 자리. */
    private static final int WEBP_EXIF_FLAG = 0x08;

    private static final int WEBP_XMP_FLAG = 0x04;

    private static final byte[] EXIF_HEADER = {'E', 'x', 'i', 'f', 0, 0};

    /** 돌리지 않고 그대로 보여 준다는 값. 이때는 방향을 적지 않아도 된다. */
    private static final int NO_ROTATION = 1;

    private ImageMetadataCleaner() {}

    /**
     * @return 부가 정보를 지운 파일
     * @throws BrokenImageException 파일의 구조가 그 종류의 이미지가 아니다
     */
    static byte[] clean(ImageType type, byte[] data) throws BrokenImageException {
        try {
            return switch (type) {
                case JPEG -> cleanJpeg(data);
                case PNG -> cleanPng(data);
                case WEBP -> cleanWebp(data);
                case GIF -> data;
            };
        } catch (IndexOutOfBoundsException e) {
            // 조각의 길이가 파일보다 길게 적혀 있다. 잘린 파일이거나 이미지가 아닌 파일이다.
            throw new BrokenImageException();
        }
    }

    // ---------- JPEG ----------

    /**
     * JPEG은 "표시(0xFF와 한 바이트), 길이, 내용"으로 된 조각이 이어지고, SOS 조각 뒤에 그림 데이터가 온다.
     *
     * <p>그림이 끝나는 곳(EOI)에서 멈춘다. 휴대폰은 그 뒤에 다른 사진이나 짧은 영상을 더 붙여 두기도 하는데, 거기에도
     * 위치가 들어 있을 수 있다.
     */
    private static byte[] cleanJpeg(byte[] data) throws BrokenImageException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 64);
        out.write(0xFF);
        out.write(0xD8);
        boolean hasImage = false;
        boolean hasOrientation = false;
        int position = 2;
        while (true) {
            position = nextJpegMarker(data, position);
            if (position < 0) {
                break;
            }
            int marker = data[position + 1] & 0xFF;
            if (marker == 0xD9) {
                break;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD8)) {
                // 길이와 내용이 없는 표시다. 그림 데이터 밖에서는 뜻이 없어서 버린다.
                position += 2;
                continue;
            }
            int length = unsignedShort(data, position + 2);
            int end = position + 2 + length;
            if (length < 2 || end > data.length) {
                throw new BrokenImageException();
            }
            int contentStart = position + 4;
            if (marker == 0xE1 && startsWith(data, contentStart, end, EXIF_HEADER)) {
                int orientation = orientationOf(data, contentStart, end);
                if (orientation != NO_ROTATION && !hasOrientation) {
                    writeJpegOrientation(out, orientation);
                    hasOrientation = true;
                }
            } else if (keepsJpegSegment(marker, data, contentStart, end)) {
                out.write(data, position, end - position);
            }
            position = end;
            if (marker == 0xDA) {
                hasImage = true;
                int scanEnd = jpegScanEnd(data, position);
                out.write(data, position, scanEnd - position);
                position = scanEnd;
            }
        }
        if (!hasImage) {
            throw new BrokenImageException();
        }
        out.write(0xFF);
        out.write(0xD9);
        return out.toByteArray();
    }

    private static boolean keepsJpegSegment(int marker, byte[] data, int start, int end) {
        return switch (marker) {
            // 크기와 비율
            case 0xE0 -> startsWith(data, start, end, ascii("JFIF\0"));
            // 색 정보. 같은 자리에 든 다른 것(함께 저장된 사진들의 목록 등)은 버린다.
            case 0xE2 -> startsWith(data, start, end, ascii("ICC_PROFILE\0"));
            // 색을 저장한 방법. 없으면 색이 다르게 보이는 파일이 있다.
            case 0xEE -> startsWith(data, start, end, ascii("Adobe"));
            // 나머지 APP 조각(0xE0~0xEF)과 설명 글(0xFE)은 버린다. 그 밖은 그림을 푸는 데 필요하다.
            default -> (marker < 0xE0 || marker > 0xEF) && marker != 0xFE;
        };
    }

    private static void writeJpegOrientation(ByteArrayOutputStream out, int orientation) {
        byte[] exif = orientationOnly(orientation);
        int length = 2 + EXIF_HEADER.length + exif.length;
        out.write(0xFF);
        out.write(0xE1);
        out.write(length >> 8);
        out.write(length);
        out.writeBytes(EXIF_HEADER);
        out.writeBytes(exif);
    }

    /** 다음 표시의 위치. 0xFF가 여러 개 이어지면 마지막 것이 표시의 시작이다. 더 없으면 -1이다. */
    private static int nextJpegMarker(byte[] data, int from) {
        for (int i = from; i + 1 < data.length; i++) {
            int next = data[i + 1] & 0xFF;
            if (data[i] == (byte) 0xFF && next != 0x00 && next != 0xFF) {
                return i;
            }
        }
        return -1;
    }

    /** 그림 데이터가 끝나는 곳. 데이터 안의 0xFF 0x00과 0xFF 0xD0~0xD7은 표시가 아니라 데이터의 일부다. */
    private static int jpegScanEnd(byte[] data, int from) {
        int position = from;
        while (true) {
            position = nextJpegMarker(data, position);
            if (position < 0) {
                return data.length;
            }
            int marker = data[position + 1] & 0xFF;
            if (marker < 0xD0 || marker > 0xD7) {
                return position;
            }
            position += 2;
        }
    }

    // ---------- PNG ----------

    /** PNG는 "길이, 이름 네 글자, 내용, 검사값"으로 된 조각이 이어지고 IEND 조각으로 끝난다. 그 뒤에 붙은 것은 버린다. */
    private static byte[] cleanPng(byte[] data) throws BrokenImageException {
        ByteBuffer buffer = ByteBuffer.wrap(data);
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 64);
        out.write(data, 0, PNG_SIGNATURE_LENGTH);
        boolean hasImage = false;
        int position = PNG_SIGNATURE_LENGTH;
        String name;
        do {
            int length = buffer.getInt(position);
            name = name(data, position + 4);
            int contentStart = position + 8;
            if (length < 0 || length > data.length - contentStart - 4) {
                throw new BrokenImageException();
            }
            if (position == PNG_SIGNATURE_LENGTH && !name.equals("IHDR")) {
                throw new BrokenImageException();
            }
            int end = contentStart + length + 4;
            if (name.equals("eXIf")) {
                int orientation = orientationOf(data, contentStart, contentStart + length);
                if (orientation != NO_ROTATION) {
                    writePngChunk(out, name, orientationOnly(orientation));
                }
            } else if (PNG_KEEP.contains(name)) {
                out.write(data, position, end - position);
            }
            hasImage |= name.equals("IDAT");
            position = end;
        } while (!name.equals("IEND"));
        if (!hasImage) {
            throw new BrokenImageException();
        }
        return out.toByteArray();
    }

    private static void writePngChunk(ByteArrayOutputStream out, String name, byte[] content) {
        CRC32 crc = new CRC32();
        crc.update(ascii(name));
        crc.update(content);
        out.writeBytes(ByteBuffer.allocate(4).putInt(content.length).array());
        out.writeBytes(ascii(name));
        out.writeBytes(content);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    // ---------- WebP ----------

    private record WebpChunk(String name, byte[] source, int start, int length) {}

    /**
     * WebP는 파일 머리(RIFF, 전체 길이, WEBP) 뒤에 "이름 네 글자, 길이, 내용"으로 된 조각이 이어진다. 내용의 길이가
     * 홀수면 0이 한 바이트 붙는다.
     */
    private static byte[] cleanWebp(byte[] data) throws BrokenImageException {
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        // 전체 길이는 앞의 8바이트를 빼고 센다. 그 뒤에 붙은 것은 버린다.
        int fileEnd = (int) Math.min(data.length, 8 + (buffer.getInt(4) & 0xFFFFFFFFL));
        List<WebpChunk> chunks = new ArrayList<>();
        boolean hasImage = false;
        boolean hasOrientation = false;
        int position = 12;
        while (position + 8 <= fileEnd) {
            String name = name(data, position);
            int length = buffer.getInt(position + 4);
            int start = position + 8;
            if (length < 0 || length > fileEnd - start) {
                throw new BrokenImageException();
            }
            if (name.equals("EXIF")) {
                int orientation = orientationOf(data, start, start + length);
                if (orientation != NO_ROTATION && !hasOrientation) {
                    byte[] exif = orientationOnly(orientation);
                    chunks.add(new WebpChunk(name, exif, 0, exif.length));
                    hasOrientation = true;
                }
            } else if (WEBP_KEEP.contains(name)) {
                chunks.add(new WebpChunk(name, data, start, length));
            }
            hasImage |= name.equals("VP8 ") || name.equals("VP8L") || name.equals("ANMF");
            position = start + length + (length & 1);
        }
        if (!hasImage) {
            throw new BrokenImageException();
        }
        return writeWebp(chunks, hasOrientation);
    }

    private static byte[] writeWebp(List<WebpChunk> chunks, boolean hasExif) {
        int size = 4;
        for (WebpChunk chunk : chunks) {
            size += 8 + chunk.length() + (chunk.length() & 1);
        }
        ByteBuffer out = ByteBuffer.allocate(8 + size).order(ByteOrder.LITTLE_ENDIAN);
        out.put(ascii("RIFF")).putInt(size).put(ascii("WEBP"));
        for (WebpChunk chunk : chunks) {
            out.put(ascii(chunk.name())).putInt(chunk.length());
            int contentStart = out.position();
            out.put(chunk.source(), chunk.start(), chunk.length());
            if (chunk.name().equals("VP8X") && chunk.length() > 0) {
                // 지운 조각이 있다고 적혀 있으면 파일의 앞뒤가 맞지 않는다.
                int flags = out.get(contentStart) & ~(WEBP_EXIF_FLAG | WEBP_XMP_FLAG);
                out.put(contentStart, (byte) (hasExif ? flags | WEBP_EXIF_FLAG : flags));
            }
            if ((chunk.length() & 1) == 1) {
                out.put((byte) 0);
            }
        }
        return out.array();
    }

    // ---------- 사진의 방향 ----------

    /**
     * EXIF에서 사진의 방향을 읽는다. EXIF의 내용은 "번호, 값의 종류, 값의 개수, 값"이 12바이트씩 이어진 목록이다.
     *
     * @return 1~8. 방향이 없거나 읽을 수 없으면 1(돌리지 않음)
     */
    private static int orientationOf(byte[] data, int start, int end) {
        // JPEG에서는 앞에 머리말이 붙는다. PNG와 WebP에는 원래 없지만 붙여 저장하는 프로그램이 있다.
        int from = startsWith(data, start, end, EXIF_HEADER) ? start + EXIF_HEADER.length : start;
        ByteBuffer exif = ByteBuffer.wrap(data, from, end - from).slice();
        try {
            short byteOrder = exif.getShort(0);
            if (byteOrder == 0x4949) {
                exif.order(ByteOrder.LITTLE_ENDIAN);
            } else if (byteOrder != 0x4D4D) {
                return NO_ROTATION;
            }
            int directory = exif.getInt(4);
            int count = exif.getShort(directory) & 0xFFFF;
            for (int i = 0; i < count; i++) {
                int entry = directory + 2 + i * 12;
                if (exif.getShort(entry) == 0x0112) {
                    int orientation = exif.getShort(entry + 8);
                    return orientation >= 1 && orientation <= 8 ? orientation : NO_ROTATION;
                }
            }
            return NO_ROTATION;
        } catch (IndexOutOfBoundsException e) {
            // 부가 정보가 깨진 것이다. 그림은 멀쩡할 수 있으니 방향만 없는 것으로 본다.
            return NO_ROTATION;
        }
    }

    /** 방향 하나만 든 EXIF를 만든다. */
    private static byte[] orientationOnly(int orientation) {
        return ByteBuffer.allocate(26)
                .putShort((short) 0x4D4D)
                .putShort((short) 42)
                // 목록이 시작하는 위치와 항목의 수
                .putInt(8)
                .putShort((short) 1)
                // 방향(0x0112), 2바이트 숫자(3), 한 개, 값
                .putShort((short) 0x0112)
                .putShort((short) 3)
                .putInt(1)
                .putShort((short) orientation)
                .putShort((short) 0)
                // 다음 목록이 없다
                .putInt(0)
                .array();
    }

    // ---------- 바이트 다루기 ----------

    private static boolean startsWith(byte[] data, int start, int end, byte[] expected) {
        if (end - start < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (data[start + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static String name(byte[] data, int position) {
        return new String(data, position, 4, StandardCharsets.ISO_8859_1);
    }

    private static int unsignedShort(byte[] data, int position) {
        return (data[position] & 0xFF) << 8 | (data[position + 1] & 0xFF);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    /** 앞부분은 이미지인데 그 뒤의 구조가 이미지가 아니다. */
    static final class BrokenImageException extends Exception {}
}
