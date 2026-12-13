package com.limbing.limbing.rank.internal.rating.event;

import java.time.LocalDate;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.limbing.limbing.gym.GymDifficultyMappingChangedEvent;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;
import com.limbing.limbing.record.RatingScoreChangedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 표준 난이도 맵핑이 바뀌면 그 짐 난이도로 등반한 기록의 표본 점수가 바뀐다 —
 * 창 안에 해당 기록을 가진 사용자의 레이팅을 다시 계산해야 한다.
 *
 * <p>[동기·같은 트랜잭션] 순수 {@code @EventListener} 다. {@link RatingVersionBumpListener} 의 version 증가와 이벤트
 * 등록이 맵핑 변경과 같은 트랜잭션이어야 롤백 시 함께 되돌아간다. 여기서 refresh 를 직접 부르면
 * 안 된다 — version 증가가 쥔 {@code rank_user_ratings} X 락을 refresh({@code REQUIRES_NEW})의 반영
 * UPDATE 가 기다리는 자기-데드락이 나고, 커밋 전이라 새 맵핑이 보이지도 않는다. 재계산은
 * {@code RatingScoreChangedListener} 가 커밋 후 비동기로 수행한다.
 *
 * <p>기록 자체는 손대지 않는다 — 기록은 gymDifficultyId 만 들고 있고 표준 난이도 환산은 계산
 * 시점에 gym API 로 해석하므로, 재계산만 태우면 새 맵핑이 반영된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GymDifficultyMappingChangedListener {

    private final RatingQueryRepository ratingQueryRepository;
    private final ApplicationEventPublisher eventPublisher;

    @EventListener
    public void handle(GymDifficultyMappingChangedEvent event) {
        // 후보 탐색은 사용자별 시간대를 모르는 단계라 하루를 넓혀 어떤 시간대의 사용자도 놓치지
        // 않게 한다. 실제 창 경계는 재계산(RatingCalculator)이 사용자 시간대로 다시 긋고,
        // 재계산은 멱등이라 과포함은 무해하다.
        LocalDate windowStart = LocalDate.now(RatingFormula.WINDOW_ZONE)
                .minusMonths(RatingFormula.WINDOW_MONTHS)
                .minusDays(1);
        List<Long> userIds = ratingQueryRepository.findUserIdsByGymDifficultySince(
                event.gymDifficultyId(), windowStart);
        if (userIds.isEmpty()) {
            return;
        }
        // 정렬이 필수다 — 한 트랜잭션이 여러 사용자의 version 행에 락을 잡으므로 획득 순서가 엇갈리면 데드락이 난다.
        userIds.stream().distinct().sorted()
                .forEach(userId -> eventPublisher.publishEvent(new RatingScoreChangedEvent(userId)));
        log.info("[user-rating] difficulty mapping changed, recalculation scheduled: gymDifficultyId={}, users={}",
                event.gymDifficultyId(), userIds.size());
    }
}
