package com.limbing.limbing.gym;

import java.time.LocalDate;

import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;

public interface ResolveProblemApi {

	/**
	 * 사용자가 <b>새로 고른</b> 분류 조합을 검증하고 문제로 해석한다. 분류가 부분이어도 검증은 항상 수행한다 —
	 * 암장이 활성이고, 홀드 색·난이도가 노출·허용표의 "개인 리소스 쓰기" 칸을 통과해야 한다(확정 항목, 또는
	 * {@code requesterId} 가 제보한 검수 대기 항목). 섹터·난이도는 홀드 색과 같은 암장이어야 한다.
	 * 등반일은 세대 판정 기준이므로, 과거 시기 등반일이면 이미 탈거된(OUTDATED) 문제에도 링크된다.
	 *
	 * <p>이미 가진 분류를 그대로 두는 저장(등반일만 옮기기 등)은 {@link #relink} 로 해석한다.
	 */
	ProblemResolution resolve(
		@NotNull Long requesterId,
		@Nullable Long sectorId,
		@Nullable Long gymDifficultyId,
		@NotNull Long gymHoldColorId,
		@NotNull LocalDate climbDate
	);

	/**
	 * 이미 존재하는 기록을 다시 해석한다. 분류 조합 해석·세대 판정은 {@link #resolve} 와 같지만,
	 * 등록 가능 여부(활성 상태)는 따지지 않는다.
	 *
	 * <p>재연결은 사용자가 새로 고르는 행위가 아니라 시스템이 기록을 옮기는 일이다. 기각·확정으로
	 * 비활성이 된 분류를 문 기록이 하나라도 있으면 관리자 작업 전체가 되돌아가고, 그 상태를
	 * 되돌릴 관리자 액션도 없다. 소속 검증(같은 암장인지)은 그대로 유지한다.
	 */
	ProblemResolution relink(
		@Nullable Long sectorId,
		@Nullable Long gymDifficultyId,
		@NotNull Long gymHoldColorId,
		@NotNull LocalDate climbDate
	);

}
