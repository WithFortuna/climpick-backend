package com.limbing.limbing.record.internal.statistics.cache;

/** [INTERNAL] 캐시 키의 탭 축. 화면 탭 하나가 캐시 엔트리 하나다. */
public enum StatisticsCacheTab {

    MONTHLY("monthly"),
    LIFETIME("lifetime"),
    COMPLETION_TREND("completion-trend"),
    CALENDAR("calendar"),
    MISSIONS("missions"),
    CARD("card");

    private final String segment;

    StatisticsCacheTab(String segment) {
        this.segment = segment;
    }

    String segment() {
        return segment;
    }
}
