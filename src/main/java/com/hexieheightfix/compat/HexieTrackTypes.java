package com.hexieheightfix.compat;

import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Hexie 轨道类型（{@link TrackMaterial.TrackType}）的运行时枚举器。
 *
 * <p><b>为什么需要它：</b>Create 的 {@code Navigation} 在构造时按车厢转向架收集
 * 「可寻路类型」：</p>
 * <pre>
 * // Navigation.&lt;init&gt;（字节码确认）
 * Set&lt;TrackType&gt; types = new HashSet&lt;&gt;();
 * types.addAll(carriage.leadingBogey().type.getValidPathfindingTypes(style));       // 第 1 节车厢
 * types.retainAll(carriage.leadingBogey().type.getValidPathfindingTypes(style));     // 其余车厢取交集
 * </pre>
 * <p>而 {@code AbstractBogeyBlock.getValidPathfindingTypes} 的默认实现只有一行：</p>
 * <pre>
 * return ImmutableSet.of(getTrackType(style));   // 只含自家 TrackType
 * </pre>
 * <p>Hexie 用的是它自己 new 的 {@code hexie:standard}，因此这个集合里<b>永远不会有 Hexie 的轨道类型</b>，
 * 导航也就不会把 Hexie 轨道当成可行路径 —— 列车开上去就停、或表现为「只能缓慢移动」。
 * 这与 {@code isOnIncompatibleTrack} 的引用比较是<b>两个独立的</b>问题。</p>
 *
 * <p>本类只做一件事：从 {@link TrackMaterial#ALL} 里挑出 {@code trackType.id} 命名空间为
 * {@code hexie} 的类型，供 Mixin 追加进寻路集合。纯 Create 公开字段访问，不依赖 Hexie 的类。</p>
 */
public final class HexieTrackTypes {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static final String HEXIE_NAMESPACE = "hexie";

    /** 已解析结果；空集合不缓存（材质注册可能尚未完成，允许下次重试）。 */
    private static volatile Set<TrackMaterial.TrackType> cached;

    private static boolean missingLogged;

    private HexieTrackTypes() {
    }

    /**
     * 所有命名空间为 {@code hexie} 的轨道类型。找不到时返回空集合（调用方应视为「不处理」）。
     */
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
            // 注册表尚未就绪：本次返回空，不缓存，下次重试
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
