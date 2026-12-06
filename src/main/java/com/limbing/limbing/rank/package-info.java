/**
 * 랭크 모듈. 레이팅 계산·보관, 티어 판정, 리더보드·톺아보기·세그먼트 보드를 담당한다.
 *
 * <p>기록은 {@code record::domain} 으로 읽기만 한다 — 쓰는 쪽은 소유 모듈뿐이다. 계정 상태·신원 같은 사용자 정보는
 * user 모듈의 PUBLIC API 로만 묻고 user 의 엔티티는 읽지 않는다.
 * record 는 rank 를 모르므로 레이팅 재계산 신호는 record 의 공개 이벤트로 받는다.
 */
@ApplicationModule(
        allowedDependencies = {"common::exception", "gym", "user", "crew", "record", "record::domain"}
)
package com.limbing.limbing.rank;

import org.springframework.modulith.ApplicationModule;
