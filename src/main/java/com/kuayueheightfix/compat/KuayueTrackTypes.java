package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Kuayue 轨道类型（{@link TrackMaterial.TrackType}）的运行时枚举器。
 *
 * <p><b>为什么需要它：</b>Create 的 {@code Navigation.search(...)} 会按车厢转向架收集
 * 「可寻路类型」并取交集：</p>
 * <pre>
 * types.addAll(首节车厢.leadingBogey().type.getValidPathfindingTypes(style));
 * types.retainAll(其余车厢.leadingBogey().type.getValidPathfindingTypes(style));
 * types.retainAll(其余车厢.trailingBogey().type.getValidPathfindingTypes(style));
 * if (types.isEmpty()) return;    // 直接放弃寻路
 * </pre>
 * <p>而 {@code AbstractBogeyBlock.getValidPathfindingTypes} 的默认实现只有一行
 * {@code return ImmutableSet.of(getTrackType(style));} —— Hexie 的转向架没有覆写它
 * （{@code HexieBogeyBlock.getTrackType} 是 final，固定返回 {@code hexie:standard}），
 * 于是集合里<b>永远没有 Kuayue 的轨道类型</b>，时刻表与自动驾驶认为 Kuayue 轨道不可达。</p>
 *
 * <p>本类只做一件事：从 {@link TrackMaterial#ALL} 里挑出
 * {@code trackType.id} 命名空间等于配置项的轨道类型（默认 {@code kuayue}）。</p>
 *
 * <p>Kuayue 自己注册的材质（字节码 {@code willow.train.kuayue.initial.create.AllTrackMaterial}）：
 * {@code standard}、{@code ballastless}、{@code tieless}、{@code meter}、{@code guard}，
 * 命名空间由 kasuga_lib 的 registry 决定，均为 {@code kuayue}，因此按命名空间筛选即可，
 * 不需要硬编码任何具体 ID —— Kuayue 增删材质时本模组无需改动。</p>
 */
public final class KuayueTrackTypes {

    private static final Logger LOGGER = LoggerFactory.getLogger("KuayueHeightFix");

    /** 已解析结果，同时记录解析时使用的命名空间（命名空间可配置，变了需要重算）。 */
    private static volatile Set<TrackMaterial.TrackType> cached;

    private static volatile String cachedNamespace;

    private static boolean missingLogged;

    private KuayueTrackTypes() {
    }

    /**
     * 所有属于目标命名空间（默认 {@code kuayue}）的轨道类型。
     * 找不到时返回空集合（调用方应视为「不处理」）。
     */
    public static Set<TrackMaterial.TrackType> all() {
        String namespace = KuayueHeightConfig.trackNamespace();
        Set<TrackMaterial.TrackType> local = cached;
        if (local != null && namespace.equals(cachedNamespace)) {
            return local;
        }
        Set<TrackMaterial.TrackType> found = new LinkedHashSet<>();
        try {
            for (TrackMaterial material : TrackMaterial.ALL.values()) {
                if (material == null || material.trackType == null) {
                    continue;
                }
                ResourceLocation typeId = material.trackType.id;
                if (typeId != null && namespace.equals(typeId.getNamespace())) {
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
                LOGGER.warn("[KuayueHeightFix] 未在 TrackMaterial.ALL 中找到命名空间为 {} 的轨道类型，"
                        + "本次不扩充寻路集合（若时刻表无法把 Kuayue 轨道规划进路线，请把此日志反馈给作者）",
                        namespace);
            }
            return Collections.emptySet();
        }
        Set<TrackMaterial.TrackType> immutable = Collections.unmodifiableSet(found);
        cachedNamespace = namespace;
        cached = immutable;
        LOGGER.info("[KuayueHeightFix] 已解析 {} 轨道类型 {} 个：{}", namespace, immutable.size(),
                describe(immutable));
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

    /**
     * 方块状态是否是「本模组负责的目标轨道」（默认 Kuayue 命名空间的轨道方块）。
     *
     * <p>判据与寻路扩充完全一致：轨道方块的注册表 ID 命名空间 == 配置的 {@code trackNamespace}。
     * 用注册表命名空间而不是材质对象，是因为前者不依赖 {@code TrackMaterial.ALL} 是否已注册，
     * 在交互发生的那一刻一定可用。</p>
     */
    public static boolean isTargetTrack(BlockState state) {
        if (state == null || !(state.getBlock() instanceof ITrackBlock)) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id != null && KuayueHeightConfig.trackNamespace().equals(id.getNamespace());
    }
}
