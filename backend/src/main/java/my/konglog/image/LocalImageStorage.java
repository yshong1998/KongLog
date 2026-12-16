package my.konglog.image;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 이미지를 내 컴퓨터의 폴더에 저장한다. 로컬 개발용이다. 저장한 파일은 {@link LocalImageConfig}가 보여 준다. */
@RequiredArgsConstructor
class LocalImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalImageStorage.class);

    private final Path directory;

    @Override
    public void save(String name, ImageType type, byte[] data) {
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(name), data);
        } catch (IOException e) {
            log.error("이미지를 폴더에 저장하지 못했다.", e);
            throw ImageApiException.uploadFailed();
        }
    }
}
