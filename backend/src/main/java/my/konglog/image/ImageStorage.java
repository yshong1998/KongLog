package my.konglog.image;

/** 이미지를 두는 곳. 어느 것을 쓸지는 {@link ImageStorageConfig}가 정한다. */
interface ImageStorage {

    /**
     * 이미지를 저장한다.
     *
     * @param name 파일 이름. 확장자를 포함한다
     * @throws ImageApiException 저장하지 못했다
     */
    void save(String name, ImageType type, byte[] data);
}
