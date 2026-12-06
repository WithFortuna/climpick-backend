package com.limbing.limbing.experiment;

/**
 * 실험군 배정. 같은 실험·같은 사용자는 언제 물어도 같은 군이다(설정이 바뀌지 않는 한).
 *
 * <p>실험이 꺼져 있으면 항상 {@link Variant#TREATMENT} 다 — 실험이 없을 때 기능은 전원에게 켜져 있어야 한다.
 */
public interface ExperimentApi {

    /**
     * 군을 정하고, 실험이 켜져 있으면 그 자리에서 노출을 기록한다. 군에 따라 경험이 갈리는 분기점에서 부른다.
     *
     * <p>노출 기록이 실패하면 예외를 그대로 던진다. 호출자가 이벤트 리스너라면 publication 이 미완료로 남아 재전달되고,
     * 같은 {@link ExposureContext#dedupKey()} 는 1건만 남으므로 다시 불러도 안전하다. 군만 돌려주고 기록을 버리면
     * 그 노출은 분석 모집단에서 조용히 빠진다.
     */
    Variant assign(Experiment experiment, Long userId, ExposureContext context);
}
