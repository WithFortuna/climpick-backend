package com.limbing.limbing.record.internal.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.limbing.limbing.common.storage.MediaUrlResolver;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.S3Error;

@ExtendWith(MockitoExtension.class)
@DisplayName("S3FileStorage 단위 테스트")
class S3FileStorageTest {

    @Mock
    private S3Client s3Client;

    @Mock
    private MediaUrlResolver mediaUrlResolver;

    @InjectMocks
    private S3FileStorage s3FileStorage;

    @Captor
    private ArgumentCaptor<DeleteObjectsRequest> requestCaptor;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(s3FileStorage, "bucket", "example-test-bucket");
    }

    @Test
    @DisplayName("여러 키를 한 번의 배치 요청으로 삭제한다")
    void shouldDeleteAllKeysInSingleRequest_whenKeysFitInOneBatch() {
        given(s3Client.deleteObjects(any(DeleteObjectsRequest.class)))
                .willReturn(DeleteObjectsResponse.builder().build());

        s3FileStorage.deleteAll(List.of("video.mp4", "thumb.jpg"));

        then(s3Client).should(times(1)).deleteObjects(requestCaptor.capture());
        List<String> requestedKeys = requestCaptor.getValue().delete().objects().stream()
                .map(ObjectIdentifier::key)
                .toList();
        assertThat(requestedKeys).containsExactly("video.mp4", "thumb.jpg");
    }

    @Test
    @DisplayName("키가 1000개를 넘으면 1000개 단위로 나눠 요청한다")
    void shouldSplitIntoChunks_whenKeysExceedBatchLimit() {
        given(s3Client.deleteObjects(any(DeleteObjectsRequest.class)))
                .willReturn(DeleteObjectsResponse.builder().build());
        List<String> keys = IntStream.range(0, 1001).mapToObj(i -> "video-" + i + ".mp4").toList();

        s3FileStorage.deleteAll(keys);

        then(s3Client).should(times(2)).deleteObjects(requestCaptor.capture());
        List<DeleteObjectsRequest> requests = requestCaptor.getAllValues();
        assertThat(requests.get(0).delete().objects()).hasSize(1000);
        assertThat(requests.get(1).delete().objects()).hasSize(1);
    }

    @Test
    @DisplayName("일부 키 삭제가 실패하면 예외를 던져 호출자가 재시도하게 한다")
    void shouldThrow_whenResponseContainsErrors() {
        given(s3Client.deleteObjects(any(DeleteObjectsRequest.class))).willReturn(DeleteObjectsResponse.builder()
                .errors(S3Error.builder().key("video.mp4").code("AccessDenied").message("denied").build())
                .build());

        assertThatThrownBy(() -> s3FileStorage.deleteAll(List.of("video.mp4")))
                .isInstanceOf(S3ObjectDeleteException.class)
                .hasMessageContaining("video.mp4")
                .extracting("code").isEqualTo("AccessDenied");
    }

    @Test
    @DisplayName("공개 URL 조립은 MediaUrlResolver에 위임한다")
    void shouldDelegateToMediaUrlResolver_whenBuildingPublicUrl() {
        // given
        given(mediaUrlResolver.toPublicUrl("videos/a.mp4"))
                .willReturn("https://cdn-old.example.com/videos/a.mp4");

        // when
        String url = s3FileStorage.toPublicUrl("videos/a.mp4");

        // then
        assertThat(url).isEqualTo("https://cdn-old.example.com/videos/a.mp4");
    }

    @Test
    @DisplayName("객체 키 역파싱은 MediaUrlResolver에 위임한다")
    void shouldDelegateToMediaUrlResolver_whenResolvingObjectKey() {
        // given
        given(mediaUrlResolver.toObjectKey("https://cdn-old.example.com/videos/a.mp4"))
                .willReturn("videos/a.mp4");

        // when
        String objectKey = s3FileStorage.toObjectKey("https://cdn-old.example.com/videos/a.mp4");

        // then
        assertThat(objectKey).isEqualTo("videos/a.mp4");
    }
}
