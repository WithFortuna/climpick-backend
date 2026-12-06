package com.limbing.limbing.rank.internal.segment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 세그먼트 보드 통합 테스트 공통. 보드 순위는 Redis 에 10분 캐시되므로 테스트마다 세그먼트 키를 비운다 —
 * 테스트 DB 의 암장 id 가 다시 쓰이면 다른 테스트의 순위를 읽게 된다.
 */
abstract class SegmentBoardTestSupport extends RankSeedSupport {

    private static final String SEGMENT_KEY_PATTERN = "rank:segment-*";

    @Autowired
    protected StringRedisTemplate stringRedisTemplate;

    @BeforeEach
    void clearSegmentCacheBefore() {
        clearSegmentCache();
    }

    @AfterEach
    void clearSegmentCacheAfter() {
        clearSegmentCache();
    }

    protected Set<String> segmentCacheKeys() {
        return stringRedisTemplate.keys(SEGMENT_KEY_PATTERN);
    }

    private void clearSegmentCache() {
        Set<String> keys = segmentCacheKeys();
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    protected ResultActions summary(long viewerId, long gymId, String period) throws Exception {
        return mockMvc.perform(authorized(get("/api/v1/ranks/segments/{gymId}", gymId), viewerId)
                .param("period", period));
    }

    protected ResultActions board(long viewerId, long gymId, String board, String period, String cursor, int size)
            throws Exception {
        MockHttpServletRequestBuilder request = authorized(
                get("/api/v1/ranks/segments/{gymId}/" + board, gymId), viewerId)
                .param("period", period)
                .param("size", String.valueOf(size));
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        return mockMvc.perform(request);
    }

    protected ResultActions champion(long viewerId, long gymId, String period, Long gymDifficultyId)
            throws Exception {
        MockHttpServletRequestBuilder request = authorized(
                get("/api/v1/ranks/segments/{gymId}/champion", gymId), viewerId)
                .param("period", period);
        if (gymDifficultyId != null) {
            request.param("gymDifficultyId", String.valueOf(gymDifficultyId));
        }
        return mockMvc.perform(request);
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, long viewerId)
            throws Exception {
        return request.header("Authorization", bearerToken(viewerId));
    }
}
