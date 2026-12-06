package com.limbing.limbing.common.web.tracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RequestTrackingPropertiesTest {

    @Test
    @DisplayName("본문 상한이 0 이하면 기동 시 실패한다")
    void shouldReject_whenBodyMaxBytesNotPositive() {
        // when / then
        assertThatThrownBy(() -> new RequestTrackingProperties(
                List.of("/api/**"), List.of(), List.of(), 0, List.of(), "X-Request-Id"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("body-max-bytes");
    }

    @Test
    @DisplayName("요청 ID 헤더 이름이 비어 있으면 기동 시 실패한다")
    void shouldReject_whenRequestIdHeaderBlank() {
        // when / then
        assertThatThrownBy(() -> new RequestTrackingProperties(
                List.of("/api/**"), List.of(), List.of(), 4096, List.of(), " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("request-id-header");
        assertThatThrownBy(() -> new RequestTrackingProperties(
                List.of("/api/**"), List.of(), List.of(), 4096, List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("경로·헤더 목록이 null 이면 빈 목록으로 바꾼다")
    void shouldDefaultToEmptyLists_whenListsNull() {
        // when
        RequestTrackingProperties properties = new RequestTrackingProperties(
                null, null, null, 4096, null, "X-Request-Id");

        // then
        assertThat(properties.includedPaths()).isEmpty();
        assertThat(properties.excludedPaths()).isEmpty();
        assertThat(properties.bodyExcludedPaths()).isEmpty();
        assertThat(properties.clientMetaHeaders()).isEmpty();
    }
}
