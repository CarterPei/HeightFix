package com.hexieheightfix.compat;

import com.hexieheightfix.config.TrackHeightConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 高度补偿量的运行时解析器。
 *
 * <p>把「读配置 + 缓存 + 日志」从 Mixin 类中拆出来，是为了让 {@code TrackHeightMixin}
 * 只保留一个静态注入处理器，<b>不向 Hexie 的目标类合并任何字段/方法</b>，
 * 从而把与第三方模组的类级耦合降到最低。</p>
 *
 * <p>配置在游戏生命周期中可能尚未加载（{@code ModConfigSpec#get} 会抛
 * {@link IllegalStateException}），因此解析失败时返回 {@code 0}（不补偿）并<b>不缓存</b>，
 * 下次调用自动重试。</p>
 */
public final class HeightCompensation {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    /** 已解析的补偿量（米）；{@code NaN} 表示尚未成功解析。 */
    private static double cachedOffset = Double.NaN;

    private static boolean appliedLogged;

    private static boolean notReadyWarned;

    private HeightCompensation() {
    }

    /**
     * 返回当前应扣减的高度差（米）。{@code 0} 表示不补偿。
     */
    public static double offsetMeters() {
        double cached = cachedOffset;
        if (!Double.isNaN(cached)) {
            return cached;
        }
        try {
            if (!TrackHeightConfig.enabled()) {
                cachedOffset = 0.0D;
                LOGGER.info("[HeightFix] enableCompensation=false，跳过 Hexie 轨道高度补偿。");
                return 0.0D;
            }
            double offset = TrackHeightConfig.effectiveOffsetMeters();
            cachedOffset = offset;
            return offset;
        } catch (Throwable notReady) {
            // 配置加载前调用会抛 IllegalStateException：静默降级，下次调用重试
            if (!notReadyWarned) {
                notReadyWarned = true;
                LOGGER.warn("[HeightFix] 配置尚未就绪，本次不补偿（稍后自动重试）：{}", notReady.toString());
            }
            return 0.0D;
        }
    }

    /**
     * 首次真正改写返回值时打印一次实证日志（便于在 latest.log 中确认注入生效）。
     *
     * @param materialId Hexie 轨道材质 id
     * @param original   Hexie 原值
     * @param adjusted   补偿后的值
     * @param offset     实际扣减量
     */
    public static void logAppliedOnce(Object materialId, double original, double adjusted, double offset) {
        if (appliedLogged) {
            return;
        }
        appliedLogged = true;
        LOGGER.info("[HeightFix] Hexie 轨道高度补偿已生效：surfaceHeight {} -> {}（偏移 {} m，材质 {}）",
                fmt(original), fmt(adjusted), fmt(offset), materialId);
    }

    private static String fmt(double value) {
        return String.format("%.6f", value);
    }
}
