package com.limbing.limbing.rank.internal.personalbest.repository;

import java.util.List;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

/** [INTERNAL] Personal Best 조회 (RANK-006). {@code records} 만 읽는다. */
public interface PersonalBestQueryRepository {

    /**
     * 한 암장(null 이면 전체 암장)·기간의 내 영상 완등 전부. 한 사람이 한 해에 남기는 기록은 많지 않아 칩·요약·페이지를
     * 한 번 읽은 목록에서 함께 만든다 — 따로 세면 칩의 완등 수와 요약·그리드가 어긋날 수 있다.
     */
    List<PersonalBestRecordRow> findVideoCompletions(Long userId, Long gymId, ClimbDateWindow window);

    /** 전체 기간·전체 암장의 내 영상 완등 전부. 성취 판정(RANK-008 D)이 최고 통합 난이도를 고르는 모집단이다. */
    List<PersonalBestRecordRow> findAllVideoCompletions(Long userId);
}
