package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 把目标轨道族（默认 {@code kuayue}）接进 Hexie 的路线 / 几何 / 转向架三层判定。
 *
 * <p>Hexie 只认自己注册的材质：{@code CreateRailwayBackend.DEFINITIONS} 的键即全集。因此三处
 * 硬闸门都在 Hexie 侧，本类只提供判定，注入由 {@code com.kuayueheightfix.mixin.bridge} 完成，
 * 不修改 Hexie 的源文件、不重写它的字节码文件。</p>
 *
 * <p>判定只读 Create 的 {@code TrackMaterial.trackType.id} 命名空间，不硬编码注册 ID，
 * 因此对方新增材质无需改代码；被配置排除的类型（默认 {@code kuayue:meter}）一律不放行。</p>
 */
public final class ForeignTrackBridge {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Set<String> LOGGED = new LinkedHashSet<>();

    private static int cachedRevision = Integer.MIN_VALUE;
    private static String namespace = "kuayue";
    private static Set<String> excluded = Set.of("kuayue:meter");
    private static boolean enabled = true;
    private static boolean bogeyTravel = true;
    private static boolean suppressLift = true;
    private static boolean relaxSeam = true;
    private static double couplerTolerance = 0.05D;
    private static double surfaceHeight = 0.375D;

    private ForeignTrackBridge() {
    }

    /** 桥接总开关。关闭后三处判定全部退回 Hexie 原生行为。 */
    public static boolean enabled() {
        refresh();
        return enabled;
    }

    /** 是否允许 Hexie 转向架在目标轨道上通行（{@code BogeyRailwayRegistry.allows} 的闸门）。 */
    public static boolean allowsBogeyTravel() {
        refresh();
        return bogeyTravel;
    }

    /** 桥接开启时是否停用实体压低。几何已提供正确轨面高度，再压低会重复修正。 */
    public static boolean suppressesEntityLift() {
        refresh();
        return suppressLift;
    }

    /** 目标轨道在 Hexie 几何里的轨面高度（米）。 */
    public static double railSurfaceHeight() {
        refresh();
        return surfaceHeight;
    }

    /** 刚性车厢车钩闭合的残差容限（米）；0 表示保持 Hexie 原生 1e-8。 */
    public static double couplerResidualTolerance() {
        refresh();
        return couplerTolerance;
    }

    /** 是否把 {@code TrackRoute.measure} 的连续性判定改为水平距离（容忍接缝高度台阶）。 */
    public static boolean relaxesSeamContinuity() {
        refresh();
        return relaxSeam;
    }

    /**
     * 记录一次接缝高度台阶。
     *
     * <p>只在「水平连续、垂直有落差」时调用，即被 {@code TrackRoute.measure} 原本会判为断开的位置。
     * 同一落差只打印一次，便于实机确认台阶量是否等于 {@code hexie 0.75 - kuayueRailHeight}。</p>
     */
    public static void noteSeamGap(double dy, double horizontal) {
        long milli = Math.round(dy * 1000.0D);
        logOnce("seam:" + milli,
                "[HeightFix/Bridge] 接缝高度台阶已容忍：Δy={} m，水平偏移={} m（原判定会抛 Disconnected route）",
                String.format("%.4f", dy), String.format("%.6f", horizontal));
    }

    public static boolean isBridgedMaterial(TrackMaterial material) {
        return material != null && isBridgedTypeId(typeId(material));
    }

    public static boolean isBridgedTypeId(ResourceLocation id) {
        refresh();
        if (id == null) {
            return false;
        }
        if (!namespace.equals(id.getNamespace())) {
            return false;
        }
        return !excluded.contains(id.toString());
    }

    private static ResourceLocation typeId(TrackMaterial material) {
        TrackMaterial.TrackType type = material.trackType;
        if (type != null && type.id != null) {
            return type.id;
        }
        return material.id;
    }

    /** 同一 key 只输出一次，避免每 tick 刷屏。 */
    public static void logOnce(String key, String message, Object... args) {
        if (!LOGGED.add(key)) {
            return;
        }
        LOGGER.info(message, args);
    }

    public static void resetLogs() {
        LOGGED.clear();
    }

    private static void refresh() {
        int revision = KuayueHeightConfig.revision();
        if (revision == cachedRevision) {
            return;
        }
        try {
            namespace = KuayueHeightConfig.trackNamespace();
            excluded = KuayueHeightConfig.excludedTrackTypes();
            enabled = KuayueHeightConfig.bridgeEnabled();
            bogeyTravel = KuayueHeightConfig.bridgeAllowsBogeyTravel();
            suppressLift = KuayueHeightConfig.bridgeSuppressesLift();
            surfaceHeight = KuayueHeightConfig.kuayueRailHeight();
            relaxSeam = KuayueHeightConfig.bridgeRelaxesSeam();
            couplerTolerance = KuayueHeightConfig.couplerResidualTolerance();
            cachedRevision = revision;
        } catch (IllegalStateException notReady) {
            // 配置尚未就绪：沿用默认值且不缓存，下次调用重试。
        }
    }
}
