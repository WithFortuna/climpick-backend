package com.limbing.limbing.rank.internal.gymvisit.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.GymLocationInfo;
import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitGymResponse;
import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitRequest;
import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitResponse;
import com.limbing.limbing.rank.internal.gymvisit.repository.GymVisitQueryRepository;
import com.limbing.limbing.rank.internal.gymvisit.repository.GymVisitRow;
import com.limbing.limbing.rank.internal.support.PersonalPeriodResponse;
import com.limbing.limbing.rank.internal.util.PersonalPeriod;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 지도 — 기간 내 암장별 방문 빈도 (RANK-007). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GymVisitQueryService {

    private static final Comparator<GymVisitGymResponse> MOST_VISITED_FIRST = Comparator
            .comparingLong(GymVisitGymResponse::visitCount).reversed()
            .thenComparing(Comparator.comparingLong(GymVisitGymResponse::completedCount).reversed())
            .thenComparing(GymVisitGymResponse::name)
            .thenComparing(GymVisitGymResponse::gymId);

    private final GymVisitQueryRepository gymVisitQueryRepository;
    private final GymApi gymApi;
    private final UserApi userApi;

    /** 비활성 암장(암장이 아닌 데이터)은 이름·좌표가 오지 않아 목록과 방문 암장 수에서 함께 빠진다. */
    public GymVisitResponse getGymVisits(Long userId, GymVisitRequest request) {
        PersonalPeriod period = PersonalPeriod.resolve(request.period(), request.year(), request.month(),
                LocalDate.now(userApi.getTimeZone(userId)));
        List<GymVisitRow> visits = gymVisitQueryRepository.summarizeVisitsByGym(userId, period.window());
        Map<Long, GymLocationInfo> locations = gymApi.getGymLocations(
                visits.stream().map(GymVisitRow::gymId).toList());
        List<GymVisitGymResponse> gyms = visits.stream()
                .filter(visit -> locations.containsKey(visit.gymId()))
                .map(visit -> toGym(visit, locations.get(visit.gymId())))
                .sorted(MOST_VISITED_FIRST)
                .toList();
        return new GymVisitResponse(PersonalPeriodResponse.from(period), gyms.size(), gyms);
    }

    private static GymVisitGymResponse toGym(GymVisitRow visit, GymLocationInfo location) {
        return new GymVisitGymResponse(visit.gymId(), location.name(), location.region(), location.latitude(),
                location.longitude(), visit.visitCount(), visit.completedCount());
    }
}
