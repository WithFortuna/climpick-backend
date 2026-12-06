package com.limbing.limbing.gym;

/**
 * 제보로 제안된 분류 항목을 실제 행으로 실체화한다.
 *
 * <p>제보 자체는 페이로드로만 남고 행을 만들지 않는다. 유저가 그 항목으로 실제 기록을 올리는 순간
 * 검수 대기 행이 생기고, 기록이 그 행을 참조한다(클라이언트는 무지개로 렌더링).
 */
public interface ProposeSchemeItemApi {

    /** 제보에 담긴 홀드 색을 검수 대기 행으로 만들고 식별자를 돌려준다. 같은 제보의 같은 색이면 기존 행을 재사용한다. */
    Long materializeHoldColor(ProposedSchemeItem proposal);

    /** 제보에 담긴 난이도를 검수 대기 행으로 만들고 식별자를 돌려준다. 같은 제보의 같은 항목이면 기존 행을 재사용한다. */
    Long materializeDifficulty(ProposedSchemeItem proposal);
}
