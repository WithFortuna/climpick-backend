package com.limbing.limbing.rank.internal.leaderboard.repository;

import java.util.Collection;
import java.util.Map;

/** [INTERNAL] 리더보드 점수 상세의 기록 썸네일 조회. */
public interface RecordThumbnailQueryRepository {

    /** 썸네일이 없는 기록은 결과 맵에 없다. */
    Map<Long, String> findThumbnailUrls(Collection<Long> recordIds);
}
