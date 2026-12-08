package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 目标轨道类型集合：从 {@link TrackMaterial#ALL} 里按 {@code trackType.id} 的命名空间枚举，
 * 不硬编码任何注册 ID，因此对方新增材质时无需改代码。
 */
public final class KuayueTrackTypes {

    /** Hexie 转向架 style 的命名空间，用于区分「谁的转向架」。 */
    public static final String HEXIE_NAMESPACE = "hexie";

    private static final Logger LOGGER = LogUtils.getLogger();

    private static int cachedRevision = -1;
    private static Set<TrackMaterial.TrackType> cached = Set.of();
    private static boolean loggedResult;

    private KuayueTrackTypes() {
    }

    /** 配置代次变化后调用，使缓存失效。 */
    public static void invalidate() {
        cachedRevision = -1;
        loggedResult = false;
    }

    public static Set<TrackMaterial.TrackType> allowed() {
        int revision = KuayueHeightConfig.revision();
        if (revision == cachedRevision) {
            return cached;
        }
        cached = scan();
        cachedRevision = revision;
        return cached;
    }

    public static boolean isTargetNamespace(String namespace) {
        return namespace != null && !namespace.isBlank()
                && namespace.trim().equals(KuayueHeightConfig.trackNamespace());
    }

    /** 转向架 style 是否属于 Hexie —— 只有它的可寻路集合需要被扩充。 */
    public static boolean isHexieStyle(BogeyStyle style) {
        if (style == null || style.id == null) {
            return false;
        }
        return HEXIE_NAMESPACE.equals(style.id.getNamespace());
    }

    private static Set<TrackMaterial.TrackType> scan() {
        String target = KuayueHeightConfig.trackNamespace();
        Set<TrackMaterial.TrackType> found = new LinkedHashSet<>();
        Set<String> excluded = new LinkedHashSet<>();
        for (TrackMaterial material : TrackMaterial.ALL.values()) {
            if (material == null || material.trackType == null) {
                continue;
            }
            ResourceLocation id = material.trackType.id;
            if (id == null || !target.equals(id.getNamespace())) {
                continue;
            }
            if (KuayueHeightConfig.isTrackTypeExcluded(id.toString())) {
                excluded.add(id.toString());
                continue;
            }
            found.add(material.trackType);
        }
        logOnce(found, excluded);
        return found;
    }

    private static void logOnce(Set<TrackMaterial.TrackType> found, Set<String> excluded) {
        if (loggedResult) {
            return;
        }
        loggedResult = true;
        String names = found.stream()
                .map(type -> type.id.toString())
                .sorted()
                .collect(Collectors.joining(", "));
        if (found.isEmpty()) {
            LOGGER.warn("[HeightFix/Reverse/Track] 未在 TrackMaterial.ALL 中找到命名空间为 {} 的轨道类型；"
                            + "寻路扩充与不兼容放宽将不生效（若 Kuayue 尚未注册完成，稍后会自动重试）",
                    KuayueHeightConfig.trackNamespace());
            return;
        }
        LOGGER.info("[HeightFix/Reverse/Track] 目标轨道类型 {} 个：{}", found.size(), names);
        if (!excluded.isEmpty()) {
            LOGGER.info("[HeightFix/Reverse/Track] 已按配置排除：{}", String.join(", ", excluded));
        }
    }
}
