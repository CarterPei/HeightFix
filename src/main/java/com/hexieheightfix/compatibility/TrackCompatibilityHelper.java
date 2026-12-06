package com.hexieheightfix.compatibility;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 轨道识别辅助类。
 *
 * <p>依据「真实 jar 反编译」确认的模组身份：</p>
 * <ul>
 *   <li>Hexie（CRH 和谐号）：modId = {@code hexie}，包 {@code willow.train.hexie} / {@code dev.hexie}。</li>
 *   <li>Kuayue（跨越）：modId = {@code kuayue}，包 {@code willow.train.kuayue}。</li>
 *   <li>共享库：modId = {@code kasuga_lib}。</li>
 * </ul>
 *
 * <p>识别策略：优先使用注册表 ID 的命名空间（namespace），命中即归类；未命中返回
 * {@link TrackType#UNKNOWN}，不依赖方块名称或纹理特征。</p>
 *
 * <p><b>注意：</b>由于 Hexie 与 Kuayue 的轨道方块均继承 Create 的
 * {@code TrackBlock} 并实现 {@code ITrackBlock}，仅靠 {@code create} 命名空间无法区分
 * 二者，必须依赖各自模组的命名空间（{@code hexie} / {@code kuayue}）。</p>
 */
public final class TrackCompatibilityHelper {

    /** Hexie（CRH 和谐号）的真实 Mod ID（已由 jar 核实）。 */
    public static final String HEXIE_NAMESPACE = "hexie";

    /** Kuayue（跨越）的真实 Mod ID（已由 jar 核实）。 */
    public static final String KUAYUE_NAMESPACE = "kuayue";

    /** Create 本体的命名空间。 */
    public static final String CREATE_NAMESPACE = "create";

    private TrackCompatibilityHelper() {
    }

    /** 目标轨道是否属于受支持的类型（Hexie 或 Kuayue）。 */
    public static boolean isSupportedTrack(BlockState state) {
        TrackType type = classify(state);
        return type == TrackType.HEXIE || type == TrackType.KUAYUE;
    }

    public static boolean isHexie(BlockState state) {
        return classify(state) == TrackType.HEXIE;
    }

    public static boolean isKuayue(BlockState state) {
        return classify(state) == TrackType.KUAYUE;
    }

    public static boolean isCreateTrack(BlockState state) {
        return classify(state) == TrackType.CREATE;
    }

    /** 对 BlockState 做类型分类。 */
    public static TrackType classify(BlockState state) {
        if (state == null) {
            return TrackType.UNKNOWN;
        }
        return classify(state.getBlock());
    }

    /** 对 Block 做类型分类。 */
    public static TrackType classify(Block block) {
        if (block == null) {
            return TrackType.UNKNOWN;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) {
            return TrackType.UNKNOWN;
        }
        String ns = id.getNamespace();
        return switch (ns) {
            case HEXIE_NAMESPACE -> TrackType.HEXIE;
            case KUAYUE_NAMESPACE -> TrackType.KUAYUE;
            case CREATE_NAMESPACE -> TrackType.CREATE;
            default -> TrackType.UNKNOWN;
        };
    }

    /** 取方块注册表 ID 的命名空间；无则返回空串。 */
    public static String namespaceOf(BlockState state) {
        if (state == null) {
            return "";
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id == null ? "" : id.getNamespace();
    }
}
