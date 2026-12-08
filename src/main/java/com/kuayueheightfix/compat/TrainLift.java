package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * 列车实体高度修正：Hexie 列车驶上 Kuayue 轨道时压低实体。
 *
 * <p>判据刻意保守：只有「两端都在目标轨道上」且「两端转向架都属于 Hexie」时才施加偏移。
 * 两端状态不一致（跨轨道接缝）时不施加任何偏移并输出一次诊断，避免只凭前端就给整节车厢
 * 一个错误的刚性位移。</p>
 */
public final class TrainLift {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean loggedApplied;
    private static boolean loggedSeam;
    private static boolean loggedBogey;
    private static boolean loggedNotReady;

    private TrainLift() {
    }

    public static Vec3 adjust(Carriage carriage, Vec3 pos) {
        if (pos == null) {
            return null;
        }
        double offset = offsetFor(carriage);
        if (offset == 0.0D) {
            return pos;
        }
        return pos.add(0.0D, offset, 0.0D);
    }

    public static double offsetFor(Carriage carriage) {
        if (carriage == null) {
            return 0.0D;
        }
        if (!KuayueHeightConfig.entityLiftEnabled()) {
            return 0.0D;
        }
        if (ForeignTrackBridge.enabled() && ForeignTrackBridge.suppressesEntityLift()) {
            ForeignTrackBridge.logOnce("lift-off",
                    "[HeightFix/Bridge] 轨面高度已由路线几何接管（{} m），实体压低停用；"
                            + "若实机悬空，把 [bridge] suppressEntityLift 改为 false",
                    String.format("%.4f", ForeignTrackBridge.railSurfaceHeight()));
            return 0.0D;
        }
        String target = KuayueHeightConfig.trackNamespace();
        boolean leadingTarget = TrackSampler.onTarget(carriage, true, target);
        boolean trailingTarget = TrackSampler.onTarget(carriage, false, target);
        if (!leadingTarget && !trailingTarget) {
            return 0.0D;
        }
        if (!leadingTarget || !trailingTarget) {
            logSeamOnce(carriage, leadingTarget, trailingTarget, target);
            return 0.0D;
        }
        if (KuayueHeightConfig.onlyHexieBogey() && !isHexieBogeyPair(carriage)) {
            logBogeyOnce(carriage);
            return 0.0D;
        }
        double offset = configuredOffset();
        if (offset != 0.0D) {
            logAppliedOnce(offset);
        }
        return offset;
    }

    private static double configuredOffset() {
        try {
            return KuayueHeightConfig.entityLiftMeters() + KuayueHeightConfig.extraLiftPixels() / 16.0D;
        } catch (IllegalStateException notReady) {
            if (!loggedNotReady) {
                loggedNotReady = true;
                LOGGER.info("[HeightFix/Reverse/Lift] 配置尚未加载完成，暂不修正高度（稍后自动重试）");
            }
            return 0.0D;
        }
    }

    private static boolean isHexieBogeyPair(Carriage carriage) {
        return isHexieBogey(carriage.leadingBogey()) && isHexieBogey(carriage.trailingBogey());
    }

    private static boolean isHexieBogey(CarriageBogey bogey) {
        return bogey != null && KuayueTrackTypes.isHexieStyle(bogey.getStyle());
    }

    private static void logAppliedOnce(double offset) {
        if (loggedApplied) {
            return;
        }
        loggedApplied = true;
        LOGGER.info("[HeightFix/Reverse/Lift] 高度修正已生效：{} m（仅限 {} 轨道上的 Hexie 转向架；负值 = 压低）",
                String.format("%+.4f", offset), KuayueHeightConfig.trackNamespace());
    }

    private static void logSeamOnce(Carriage carriage, boolean leading, boolean trailing, String target) {
        if (loggedSeam) {
            return;
        }
        loggedSeam = true;
        LOGGER.info("[HeightFix/Reverse/Lift] 车厢两端轨道不一致（前={} 后={}，目标={}），"
                        + "本次不施加高度修正以避免接缝处跳动；车厢={}",
                TrackSampler.family(carriage, true, target),
                TrackSampler.family(carriage, false, target),
                target, describe(carriage));
    }

    private static void logBogeyOnce(Carriage carriage) {
        if (loggedBogey) {
            return;
        }
        loggedBogey = true;
        LOGGER.info("[HeightFix/Reverse/Lift] 车厢位于 {} 轨道上，但转向架不属于 Hexie，按配置不修正高度；车厢={}",
                KuayueHeightConfig.trackNamespace(), describe(carriage));
    }

    private static String describe(Carriage carriage) {
        try {
            CarriageBogey leading = carriage.leadingBogey();
            CarriageBogey trailing = carriage.trailingBogey();
            return "前转向架=" + styleId(leading) + "，后转向架=" + styleId(trailing)
                    + "，前轨道=" + TrackSampler.typeId(carriage, true)
                    + "，后轨道=" + TrackSampler.typeId(carriage, false);
        } catch (RuntimeException failure) {
            return "读取失败：" + failure;
        }
    }

    private static String styleId(CarriageBogey bogey) {
        if (bogey == null || bogey.getStyle() == null || bogey.getStyle().id == null) {
            return "?";
        }
        return bogey.getStyle().id.toString();
    }
}
