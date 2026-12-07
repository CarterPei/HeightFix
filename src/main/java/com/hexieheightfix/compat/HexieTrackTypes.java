package com.hexieheightfix.compat;

import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class HexieTrackTypes {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static final String HEXIE_NAMESPACE = "hexie";

    private static volatile Set<TrackMaterial.TrackType> cached;

    private static boolean missingLogged;

    private HexieTrackTypes() {
    }

    public static Set<TrackMaterial.TrackType> all() {
        Set<TrackMaterial.TrackType> local = cached;
        if (local != null) {
            return local;
        }
        Set<TrackMaterial.TrackType> found = new LinkedHashSet<>();
        try {
            for (TrackMaterial material : TrackMaterial.ALL.values()) {
                if (material == null || material.trackType == null) {
                    continue;
                }
                ResourceLocation typeId = material.trackType.id;
                if (typeId != null && HEXIE_NAMESPACE.equals(typeId.getNamespace())) {
                    found.add(material.trackType);
                }
            }
        } catch (Throwable failure) {

            return Collections.emptySet();
        }
        if (found.isEmpty()) {
            if (!missingLogged) {
                missingLogged = true;
                LOGGER.warn("[HeightFix] 未在 TrackMaterial.ALL 中找到命名空间为 hexie 的轨道类型，"
                        + "本次不扩充寻路类型集合（若列车无法开上 Hexie 轨道，请把此日志反馈给作者）");
            }
            return Collections.emptySet();
        }
        Set<TrackMaterial.TrackType> immutable = Collections.unmodifiableSet(found);
        cached = immutable;
        LOGGER.info("[HeightFix] 已解析 Hexie 轨道类型 {} 个：{}", immutable.size(), describe(immutable));
        return immutable;
    }

    private static String describe(Set<TrackMaterial.TrackType> types) {
        StringBuilder sb = new StringBuilder();
        for (TrackMaterial.TrackType type : types) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(type.id);
        }
        return sb.toString();
    }
}
