package com.hexieheightfix.compat;

import com.hexieheightfix.config.TrackHeightConfig;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TrainLift {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static final String HEXIE_NAMESPACE = "hexie";

    private static double cachedLift = Double.NaN;

    private static boolean appliedLogged;

    private static boolean notReadyWarned;

    private static boolean mismatchWarned;

    private TrainLift() {
    }

    public static Vec3 adjust(Carriage carriage, Vec3 pos) {
        if (pos == null) {
            return null;
        }
        double lift = offsetFor(carriage);
        if (lift == 0.0D) {
            return pos;
        }
        return pos.add(0.0D, lift, 0.0D);
    }

    public static double offsetFor(Carriage carriage) {
        if (carriage == null) {
            return 0.0D;
        }
        double lift = liftMeters();
        if (lift == 0.0D) {
            return 0.0D;
        }
        if (!isOnHexieTrack(carriage)) {
            return 0.0D;
        }
        if (onlyForeignBogey() && isHexieBogey(carriage)) {
            return 0.0D;
        }
        logAppliedOnce(lift);
        return lift;
    }

    public static boolean isOnHexieTrack(Carriage carriage) {
        return isOnHexieTrackEnd(carriage, true);
    }

    public static boolean isOnHexieTrackEnd(Carriage carriage, boolean leading) {
        if (carriage == null) {
            return false;
        }
        ResourceLocation typeId = null;
        try {
            TravellingPoint point = leading ? carriage.getLeadingPoint() : carriage.getTrailingPoint();
            if (point != null) {
                TrackEdge edge = point.edge;
                TrackMaterial material = edge == null ? null : edge.getTrackMaterial();
                if (material != null && material.trackType != null) {
                    typeId = material.trackType.id;
                }
            }
        } catch (Throwable ignored) {

        }
        return typeId != null && HEXIE_NAMESPACE.equals(typeId.getNamespace());
    }

    private static boolean isHexieBogey(Carriage carriage) {
        try {
            CarriageBogey bogey = carriage.leadingBogey();
            if (bogey == null || bogey.getStyle() == null || bogey.getStyle().id == null) {
                return false;
            }
            return HEXIE_NAMESPACE.equals(bogey.getStyle().id.getNamespace());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static double liftMeters() {
        double cached = cachedLift;
        if (!Double.isNaN(cached)) {
            return cached;
        }
        try {
            if (!TrackHeightConfig.entityLiftEnabled()) {
                cachedLift = 0.0D;
                LOGGER.info("[HeightFix] enableEntityLift=false，跳过列车实体抬升。");
                return 0.0D;
            }
            double base = TrackHeightConfig.entityLiftMeters();

            try {
                double derived = TrackHeightConfig.hexieRailHeight() - TrackHeightConfig.kuayueRailHeight();
                if (Math.abs(base - derived) > 0.02D && !mismatchWarned) {
                    mismatchWarned = true;
                    LOGGER.warn("[HeightFix] entityLiftMeters={} 与实测高度差 {} 不一致（差 {}），"
                                    + "建议把 entityLiftMeters 设为 {} 或同步修改 hexieRailHeight/kuayueRailHeight",
                            String.format("%.4f", base), String.format("%.4f", derived),
                            String.format("%.4f", Math.abs(base - derived)), String.format("%.4f", derived));
                }
            } catch (Throwable ignored) {

            }
            double extra = TrackHeightConfig.extraLiftPixels() / 16.0D;
            double value = base + extra;
            cachedLift = value;
            return value;
        } catch (Throwable notReady) {
            if (!notReadyWarned) {
                notReadyWarned = true;
                LOGGER.warn("[HeightFix] 配置尚未就绪，本次不抬升列车（稍后自动重试）：{}", notReady.toString());
            }
            return 0.0D;
        }
    }

    private static boolean onlyForeignBogey() {
        try {
            return TrackHeightConfig.onlyForeignBogey();
        } catch (Throwable notReady) {
            return true;
        }
    }

    private static void logAppliedOnce(double lift) {
        if (appliedLogged) {
            return;
        }
        appliedLogged = true;
        String extra;
        try {
            extra = String.valueOf(TrackHeightConfig.extraLiftPixels());
        } catch (Throwable notReady) {
            extra = "?";
        }
        LOGGER.info("[HeightFix] 列车实体抬升已生效：+{} m（entityLiftMeters + {} 像素；仅限 Hexie 轨道上的外来转向架）",
                String.format("%.4f", lift), extra);
    }
}
