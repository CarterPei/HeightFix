package com.kuayueheightfix.compat;

import net.minecraft.resources.ResourceLocation;

/**
 * 轨道族分类。目标命名空间由配置决定，因此不把 kuayue / hexie 写死在枚举里。
 */
public enum TrackFamily {
    CREATE,
    HEXIE,
    KUAYUE,
    OTHER,
    UNKNOWN;

    public static TrackFamily of(ResourceLocation typeId, String targetNamespace) {
        if (typeId == null) {
            return UNKNOWN;
        }
        return ofNamespace(typeId.getNamespace(), targetNamespace);
    }

    /** 纯逻辑入口：不依赖任何 Minecraft 对象，可直接单元测试。 */
    public static TrackFamily ofNamespace(String namespace, String targetNamespace) {
        if (namespace == null || namespace.isBlank()) {
            return UNKNOWN;
        }
        if (targetNamespace != null && !targetNamespace.isBlank() && namespace.equals(targetNamespace)) {
            return KUAYUE;
        }
        return switch (namespace) {
            case "create" -> CREATE;
            case "hexie" -> HEXIE;
            default -> OTHER;
        };
    }
}
