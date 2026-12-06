package com.limbing.video.core.storage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("RecordVideoArtifactKeys 단위 테스트")
class RecordVideoArtifactKeysTest {

    @Test
    @DisplayName("썸네일 키는 keyPrefix + thumbnails/ 폴더에 원본 파일명 기반 .jpg 로 파생된다")
    void shouldDeriveThumbnailKey_fromSourceKey() {
        RecordVideoArtifactKeys keys = keysWithPrefix("dev/");

        assertThat(keys.thumbnailKeyOf("records/abc_123.mov")).isEqualTo("dev/thumbnails/abc_123.jpg");
    }

    @Test
    @DisplayName("keyPrefix 가 비어 있으면 썸네일 키에 prefix 없이 파생된다")
    void shouldDeriveThumbnailKey_withoutPrefix() {
        RecordVideoArtifactKeys keys = keysWithPrefix("");

        assertThat(keys.thumbnailKeyOf("records/abc.mp4")).isEqualTo("thumbnails/abc.jpg");
    }

    @Test
    @DisplayName("원본에 확장자가 없어도 썸네일 키는 .jpg 로 파생된다")
    void shouldDeriveThumbnailKey_whenSourceHasNoExtension() {
        RecordVideoArtifactKeys keys = keysWithPrefix("");

        assertThat(keys.thumbnailKeyOf("records/abc")).isEqualTo("thumbnails/abc.jpg");
    }

    @Test
    @DisplayName("트랜스코딩 키는 원본 키의 확장자를 떼고 _web.mp4 접미사를 붙인다")
    void shouldDeriveTranscodedKey_fromSourceKey() {
        RecordVideoArtifactKeys keys = keysWithPrefix("dev/");

        assertThat(keys.transcodedKeyOf("records/abc_123.mov")).isEqualTo("records/abc_123_web.mp4");
    }

    @Test
    @DisplayName("원본에 확장자가 없어도 트랜스코딩 키에 _web.mp4 접미사를 붙인다")
    void shouldDeriveTranscodedKey_whenSourceHasNoExtension() {
        RecordVideoArtifactKeys keys = keysWithPrefix("");

        assertThat(keys.transcodedKeyOf("records/abc")).isEqualTo("records/abc_web.mp4");
    }

    private RecordVideoArtifactKeys keysWithPrefix(String keyPrefix) {
        return new RecordVideoArtifactKeys(keyPrefix);
    }
}
