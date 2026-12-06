package com.hexieheightfix.compatibility;

/**
 * 轨道类型枚举。
 *
 * <p>用于对轨道来源做统一分类，后续高度补偿 / 迁移逻辑只根据此枚举做分支，
 * 避免到处散落字符串判断。</p>
 */
public enum TrackType {

    /** 原版 Create 轨道 —— 不做任何补偿。 */
    CREATE,

    /** Hexie 轨道 —— 需要高度补偿。 */
    HEXIE,

    /** Kuayue 轨道 —— 保持原高度，不做补偿。 */
    KUAYUE,

    /** 其他未知铁路模组的轨道 —— 不做补偿，保持原行为。 */
    UNKNOWN
}
