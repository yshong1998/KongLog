package my.konglog.image;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 테스트가 진짜 S3 대신 쓰는 서버. 내 컴퓨터 안에서만 열린다.
 *
 * <p>S3를 흉내 내지 않는다. 받은 요청을 모아 두고, 정해 둔 상태 코드로만 대답한다. 접속 키가 맞는지도 보지 않는다.
 */
class FakeS3 implements AutoCloseable {

    record Received(String method, String path, Headers headers, byte[] body) {}

    private final HttpServer server;

    private final List<Received> received = new CopyOnWriteArrayList<>();

    private volatile int status = 200;

    FakeS3() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            byte[] body = exchange.getRequestBody().readAllBytes();
            String encoding = exchange.getRequestHeaders().getFirst("Content-Encoding");
            if (encoding != null && encoding.contains("aws-chunked")) {
                body = decodeChunks(body);
            }
            received.add(new Received(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders(),
                    body));
            exchange.sendResponseHeaders(status, -1);
        }
    }

    /**
     * AWS SDK가 본문을 나눠 보내는 형식(aws-chunked)을 원래 데이터로 되돌린다. 진짜 S3도 풀어서 저장한다.
     *
     * <p>"길이(16진수)와 줄바꿈, 데이터와 줄바꿈"이 이어지고, 길이가 0이면 끝이다. 그 뒤에는 검사값이 온다.
     */
    private static byte[] decodeChunks(byte[] body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int position = 0;
        while (true) {
            int lineEnd = position;
            while (body[lineEnd] != '\r') {
                lineEnd++;
            }
            String line = new String(body, position, lineEnd - position, StandardCharsets.US_ASCII);
            int length = Integer.parseInt(line.split(";")[0], 16);
            if (length == 0) {
                return out.toByteArray();
            }
            out.write(body, lineEnd + 2, length);
            position = lineEnd + 2 + length + 2;
        }
    }

    String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    List<Received> received() {
        return received;
    }

    void respondWith(int status) {
        this.status = status;
    }

    void reset() {
        received.clear();
        status = 200;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
