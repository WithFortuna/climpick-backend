package com.limbing.limbing.rank.internal.leaderboard.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.leaderboard.dto.HighestDifficultyResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardDetailResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRatingResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRecordResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.MonthlyRatingResponse;
import com.limbing.limbing.rank.internal.leaderboard.repository.RecordThumbnailQueryRepository;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardRankInfo;
import com.limbing.limbing.rank.internal.rating.service.RatingCalculator;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.rank.internal.rating.domain.RatingSample;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.rank.internal.util.RecordRankCursor;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserTierInfo;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 리더보드 내 점수 상세 (RANK-003 ⑤⑥).
 *
 * <p>[값의 출처가 둘이다] 레이팅 값·순위는 {@code rank_user_ratings} 저장값(프로필·목록과 같아야 한다)이고, 반영 기록·
 * 최고 난이도·방문 암장은 레이팅 계산과 같은 규칙으로 지금 다시 고른 표본, 월별 추이는 같은 규칙으로 지금 다시 계산한
 * 월말 레이팅이다. 저장값은 기록 변경 이벤트와 일 1회 배치로 따라오므로 그 사이에는 헤더 레이팅과 추이 마지막 칸이
 * 잠깐 어긋날 수 있다. {@code sampleCount} 는 표본 쪽을 따른다 — 화면이
 * "반영 n / 200" 옆에 그 n 개의 목록을 보여 주므로 둘이 같아야 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LeaderboardDetailQueryService {

    private static final int MIN_SIZE = 1;
    private static final int MAX_SIZE = 50;

    private final RatingCalculator ratingCalculator;
    private final RecordThumbnailQueryRepository recordThumbnailQueryRepository;
    private final ClassificationApi classificationApi;
    private final UserApi userApi;
    private final UserRatingQueryService userRatingQueryService;
    private final LeaderboardRankQueryService leaderboardRankQueryService;

    public LeaderboardDetailResponse getDetail(Long userId, String cursor, int size) {
        Optional<UserTierInfo> tier = userRatingQueryService.getTier(userId);
        if (tier.isEmpty()) {
            return unranked();
        }
        int pageSize = Math.min(MAX_SIZE, Math.max(MIN_SIZE, size));
        RecordRankCursor decodedCursor = RecordRankCursor.decode(cursor).orElseGet(RecordRankCursor::first);

        List<RatingSample> samples = ratingCalculator.rankedSamples(userId);
        List<RatingSample> reflected = samples.subList(0, Math.min(samples.size(), RatingFormula.MAX_SAMPLE_SIZE));
        Optional<LeaderboardRankInfo> rank = leaderboardRankQueryService.getRank(userId);

        List<RatingSample> fetched = reflected.stream()
                .filter(sample -> decodedCursor.precedes(scoreOf(sample), sample.climbDate(), sample.recordId()))
                .limit(pageSize + 1L)
                .toList();
        boolean hasNext = fetched.size() > pageSize;
        List<RatingSample> page = hasNext ? fetched.subList(0, pageSize) : fetched;
        RatingSample last = page.isEmpty() ? null : page.get(page.size() - 1);
        String nextCursor = hasNext
                ? RecordRankCursor.encode(scoreOf(last), last.climbDate(), last.recordId())
                : null;

        return new LeaderboardDetailResponse(
                new LeaderboardRatingResponse(true, tier.get().rating(), reflected.size(),
                        RatingFormula.MAX_SAMPLE_SIZE),
                rank.map(LeaderboardRankInfo::rank).orElse(null),
                rank.map(LeaderboardRankInfo::sameTierRank).orElse(null),
                rank.map(LeaderboardRankInfo::total).orElse(null),
                rank.map(LeaderboardRankInfo::sameTierTotal).orElse(null),
                highestOf(reflected),
                samples.stream().map(RatingSample::gymId).distinct().count(),
                monthlyTrend(userId, LocalDate.now(userApi.getTimeZone(userId))),
                toRecords(page),
                nextCursor,
                hasNext);
    }

    private static LeaderboardDetailResponse unranked() {
        return new LeaderboardDetailResponse(
                new LeaderboardRatingResponse(false, null, 0, RatingFormula.MAX_SAMPLE_SIZE),
                null, null, null, null, null, 0, List.of(), List.of(), null, false);
    }

    private static BigDecimal scoreOf(RatingSample sample) {
        return BigDecimal.valueOf(sample.scoreValue());
    }

    /** 반영 표본은 점수 내림차순이라 맨 앞이 최고 난이도다. */
    private static HighestDifficultyResponse highestOf(List<RatingSample> reflected) {
        if (reflected.isEmpty()) {
            return null;
        }
        StandardDifficultyInfo highest = reflected.get(0).standardDifficulty();
        return new HighestDifficultyResponse(highest.standardDifficultyId(), highest.name());
    }

    /**
     * 지금 레이팅 창이 걸친 달력의 달 전부(보통 7칸), 오래된 달부터. 칸마다 그 달 말일(이번 달은 오늘)로 끝나는
     * 6개월 창의 레이팅이라 마지막 칸이 지금 레이팅의 재계산값이다. 달은 레이팅 창과 같은 사용자 타임존으로 정한다.
     */
    private List<MonthlyRatingResponse> monthlyTrend(Long userId, LocalDate today) {
        YearMonth currentMonth = YearMonth.from(today);
        List<YearMonth> months = new ArrayList<>();
        for (YearMonth month = YearMonth.from(today.minusMonths(RatingFormula.WINDOW_MONTHS));
                !month.isAfter(currentMonth); month = month.plusMonths(1)) {
            months.add(month);
        }
        List<LocalDate> asOfDates = months.stream()
                .map(month -> month.equals(currentMonth) ? today : month.atEndOfMonth())
                .toList();
        List<BigDecimal> ratings = ratingCalculator.ratingsAsOf(userId, asOfDates);
        List<MonthlyRatingResponse> trend = new ArrayList<>();
        for (int index = 0; index < months.size(); index++) {
            trend.add(new MonthlyRatingResponse(months.get(index).toString(), ratings.get(index)));
        }
        return trend;
    }

    private List<LeaderboardRecordResponse> toRecords(List<RatingSample> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<Long, String> thumbnails = recordThumbnailQueryRepository.findThumbnailUrls(
                page.stream().map(RatingSample::recordId).toList());
        Map<Long, String> gymNames = classificationApi.getGymNames(page.stream()
                .map(RatingSample::gymId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        return page.stream()
                .map(sample -> new LeaderboardRecordResponse(
                        sample.recordId(),
                        thumbnails.get(sample.recordId()),
                        sample.gymId(),
                        sample.gymId() == null ? null : gymNames.get(sample.gymId()),
                        sample.standardDifficulty().name(),
                        sample.climbDate(),
                        sample.scoreValue()))
                .toList();
    }
}
