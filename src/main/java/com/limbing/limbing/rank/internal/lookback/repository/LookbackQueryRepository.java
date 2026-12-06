package com.limbing.limbing.rank.internal.lookback.repository;

import java.util.Collection;
import java.util.List;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

/** [INTERNAL] 톺아보기 레이팅 표본 조회. 표본 조건은 10.1 ① 이며 통합 난이도 매핑 여부는 호출부가 판정한다. */
public interface LookbackQueryRepository {

    /**
     * @param userIds null 이면 사용자를 제한하지 않는다. 빈 컬렉션은 넘기지 않는다
     */
    List<UserDifficultyCountRow> countSamplesByUserAndDifficulty(ClimbDateWindow period, Collection<Long> userIds);

    List<LookbackSampleRow> findSamples(Long userId, ClimbDateWindow period);
}
