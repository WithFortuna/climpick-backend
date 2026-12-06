package com.limbing.limbing.gym;

/**
 * 영상 업로드 시 함께 지정된 "아직 확정되지 않은" 분류 항목.
 *
 * <p>새 색·라벨은 반드시 체계 제보를 먼저 거치므로 {@code reportId} 가 항상 있다.
 * 서버는 그 제보 payload 에 실제로 담긴 항목인지 확인한 뒤에만 행을 만든다 —
 * 제보하지 않은 값이 업로드로 흘러드는 것을 막는다.
 *
 * <p>색 축이면 {@code hexCode} 만, 라벨 난이도면 {@code label} 만 채운다.
 */
public record ProposedSchemeItem(
        Long reportId,
        String hexCode,
        String label
) {

    public ProposedSchemeItem {
        if (reportId == null) {
            throw new IllegalArgumentException("reportId is required — 새 항목은 체계 제보를 먼저 거쳐야 한다");
        }
        if ((hexCode == null) == (label == null)) {
            throw new IllegalArgumentException("hexCode 와 label 중 정확히 하나만 지정해야 한다");
        }
    }
}
