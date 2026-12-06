package com.limbing.video.core.storage;

import java.nio.file.Path;

/**
 * [video-core] 후처리 파이프라인이 쓰는 객체 스토리지(S3 호환, 운영·테스트는 R2) 포트.
 *
 * <p>앱은 기존 {@code S3FileStorage} 가, 워커는 자체 S3 클라이언트가 구현한다.
 * 키는 버킷 안의 객체 키 그대로다(공개 URL 조립은 앱의 몫).
 */
public interface VideoObjectStorage {

    /** 객체를 로컬 경로로 내려받는다. {@code destination} 은 아직 존재하지 않아야 한다. */
    void download(String objectKey, Path destination);

    /** 로컬 파일을 지정한 키로 업로드한다. */
    void upload(String objectKey, Path source, String contentType);
}
