package com.limbing.limbing.rank.internal.lookback.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.crew.CrewApi;
import com.limbing.limbing.crew.CrewMemberInfo;
import com.limbing.limbing.crew.CrewResponse;
import com.limbing.limbing.rank.internal.config.LookbackBandProperties.Axis;
import com.limbing.limbing.rank.internal.config.LookbackBandProperties.Band;
import com.limbing.limbing.rank.internal.config.LookbackBandProperties;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackFilterParams;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.RankPeriodType;
import com.limbing.limbing.user.IntRange;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserAttributeFilter;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 톺아보기 요청 파라미터를 검증해 {@link LookbackCriteria} 로 만든다. */
@Component
@RequiredArgsConstructor
class LookbackCriteriaResolver {

    private final LookbackBandProperties bandProperties;
    private final UserApi userApi;
    private final CrewApi crewApi;

    @Transactional(readOnly = true)
    LookbackCriteria resolve(Long viewerId, LookbackFilterParams params) {
        return resolve(viewerId, params, LocalDate.now(userApi.getTimeZone(viewerId)));
    }

    /**
     * 크루 멤버십은 캐시와 무관하게 매 요청 확인한다 — 캐시된 크루 순위를 탈퇴한 사람이 보면 안 된다.
     *
     * @param viewerToday 보는 사람 timezone 의 오늘
     */
    LookbackCriteria resolve(Long viewerId, LookbackFilterParams params, LocalDate viewerToday) {
        ClimbDateWindow period = resolvePeriod(params, viewerToday);
        LookbackScope scope = parseEnum(LookbackScope.class, params.scope(), LookbackScope.ALL);
        List<String> summary = new ArrayList<>();
        summary.add(periodLabel(period));

        Set<Long> scopeUserIds = null;
        Long crewId = null;
        switch (scope) {
            case ALL -> {
            }
            case CREW -> {
                crewId = params.crewId();
                if (crewId == null) {
                    throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
                }
                if (!crewApi.isActiveMember(crewId, viewerId)) {
                    throw new BusinessException(RankErrorType.RANK_CREW_FORBIDDEN);
                }
                scopeUserIds = new LinkedHashSet<>(crewApi.getActiveCrewMembers(crewId).stream()
                        .map(CrewMemberInfo::userId)
                        .toList());
                summary.add("크루 " + crewApi.findByIdOptional(crewId).map(CrewResponse::name).orElse(""));
            }
            case FOLLOWING -> {
                scopeUserIds = new LinkedHashSet<>(userApi.getFolloweeUserIds(viewerId));
                scopeUserIds.add(viewerId);
                summary.add("팔로잉");
            }
        }

        Band age = findBand(Axis.AGE, params.ageBand(), summary);
        String genderCode = blankToNull(params.gender());
        String gender = null;
        if (genderCode != null) {
            LookbackBandProperties.GenderOption option = bandProperties.findGender(genderCode)
                    .orElseThrow(() -> new BusinessException(RankErrorType.RANK_INVALID_FILTER));
            gender = option.code();
            summary.add(option.label());
        }
        Band weight = findBand(Axis.WEIGHT, params.weightBand(), summary);
        Band height = findBand(Axis.HEIGHT, params.heightBand(), summary);
        Band reach = findBand(Axis.REACH, params.reachBand(), summary);

        UserAttributeFilter filter = new UserAttributeFilter(gender, rangeOf(age), rangeOf(weight),
                rangeOf(height), rangeOf(reach));
        List<String> filterCodes = Arrays.asList(gender, codeOf(age), codeOf(weight), codeOf(height), codeOf(reach));
        return new LookbackCriteria(viewerId, period, scope, crewId, scopeUserIds, filter, filterCodes,
                List.copyOf(summary));
    }

    private ClimbDateWindow resolvePeriod(LookbackFilterParams params, LocalDate viewerToday) {
        return switch (parseEnum(RankPeriodType.class, params.period(), RankPeriodType.ALL)) {
            case ALL -> ClimbDateWindow.all();
            case YEAR -> ClimbDateWindow.currentYear(viewerToday);
            case MONTH -> ClimbDateWindow.month(params.year(), params.month(), viewerToday);
        };
    }

    private static String periodLabel(ClimbDateWindow period) {
        return switch (period.type()) {
            case ALL -> "전체 기간";
            case YEAR -> period.startInclusive().getYear() + "년";
            case MONTH -> period.startInclusive().getYear() + "년 " + period.startInclusive().getMonthValue() + "월";
        };
    }

    private Band findBand(Axis axis, String rawCode, List<String> summary) {
        String code = blankToNull(rawCode);
        if (code == null) {
            return null;
        }
        Band band = bandProperties.findBand(axis, code)
                .orElseThrow(() -> new BusinessException(RankErrorType.RANK_INVALID_FILTER));
        summary.add(band.label());
        return band;
    }

    private static IntRange rangeOf(Band band) {
        return band == null ? null : band.toRange();
    }

    private static String codeOf(Band band) {
        return band == null ? null : band.code();
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, E defaultValue) {
        String value = blankToNull(raw);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
