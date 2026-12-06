package com.limbing.limbing.experiment;

/** 실험군. */
public enum Variant {

    /** 기존 동작에서 실험 대상 기능만 뺀 군 */
    CONTROL,

    /** 실험 대상 기능을 받는 군. 실험이 꺼져 있으면 전원이 이 군이다 */
    TREATMENT
}
