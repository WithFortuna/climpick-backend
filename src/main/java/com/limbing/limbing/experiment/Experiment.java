package com.limbing.limbing.experiment;

/**
 * 진행 중인 실험. {@code key} 는 배정 해시의 입력이자 노출 기록·분석의 식별자라, 바꾸면 전원이 재배정된다.
 * 설계를 바꿔 다시 돌릴 때는 기존 값을 고치지 말고 버전을 올린 새 키를 쓴다.
 */
public enum Experiment {

    /** 랭크 성취 알림(RANK-008)의 재방문 효과. 설계: document/A:B테스트/랭킹_성취알림_재방문_실험.md */
    RANK_ACHIEVEMENT_NOTIFICATION("rank_achievement_notification_v1");

    private final String key;

    Experiment(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
