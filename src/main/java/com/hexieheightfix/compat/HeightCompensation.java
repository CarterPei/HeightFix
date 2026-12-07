package com.hexieheightfix.compat;

import com.hexieheightfix.config.TrackHeightConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HeightCompensation {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static double cachedOffset = Double.NaN;

    private static boolean appliedLogged;

    private static boolean notReadyWarned;

    private HeightCompensation() {
    }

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

            if (!notReadyWarned) {
                notReadyWarned = true;
                LOGGER.warn("[HeightFix] 配置尚未就绪，本次不补偿（稍后自动重试）：{}", notReady.toString());
            }
            return 0.0D;
        }
    }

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
