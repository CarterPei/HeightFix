package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.HexieTrackTypes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.track.TrackMaterial;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 让「时刻表 / 自动驾驶」能把 Hexie 轨道规划进路线。
 *
 * <h2>问题（字节码实证，Create 6.0.10）</h2>
 * <p>{@code Navigation.search(...)} 在开头按车厢收集「可寻路轨道类型」，取所有转向架的交集：</p>
 * <pre>
 * Set&lt;TrackType&gt; types = new HashSet&lt;&gt;();
 * types.addAll(首节车厢.leadingBogey().type.getValidPathfindingTypes(style));   // 偏移 86
 * types.retainAll(其余车厢.leadingBogey().type.getValidPathfindingTypes(style)); // 偏移 116
 * types.retainAll(其余车厢.trailingBogey().type.getValidPathfindingTypes(style)); // 偏移 151
 * if (types.isEmpty()) return;                                                   // 找不到路，直接放弃
 * </pre>
 * <p>Kuayue 的 7 个转向架类（{@code willow.train.kuayue.block.bogey.*.*BogeyBlock}）
 * 都<b>覆写</b>了 {@code getValidPathfindingTypes}，返回
 * {@code Set.of(自家类型, 无砟, 有砟, 护轨)} 且<b>不调用父类</b>，所以对
 * {@code AbstractBogeyBlock} 的注入（{@link BogeyCompatibilityMixin}）对它们完全无效。
 * 集合里没有 {@code hexie:standard} → 时刻表选路、自动发车、自动靠站都会认为
 * Hexie 轨道不可达。</p>
 *
 * <p><b>为什么注入 Navigation 而不是逐个注入 7 个 Kuayue 类：</b>这里是所有寻路逻辑的
 * 唯一收口（{@code findPathTo}、{@code findNearestApproachable} 都走 {@code search}），
 * 一处覆盖 Create / Kuayue / Railways / 任何第三方转向架；且不依赖第三方类名，
 * 转向架数量变化时无需改代码。</p>
 *
 * <p><b>为什么是 {@code @WrapOperation}（v1.0.1 改动）：</b>同一处调用点还要被姊妹模组
 * KuayueHeightFix 扩充（并入 Kuayue 轨道类型）。{@code @Redirect} 不能在同一指令上叠加，
 * {@code @WrapOperation} 可以链式叠加 —— 两个模组各自把集合再扩一次，互不覆盖。
 * 一次声明即覆盖全部 3 个调用点（不依赖 ordinal），Kuayue 增删调用次数也不会失效。</p>
 *
 * <p><b>只做「扩充集合」</b>：不改轨道、不改转向架、不改判定语义；扩充后仍走原有的
 * 交集逻辑，多车厢混编时依然要求每节车厢都认为 Hexie 可通行。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Navigation", remap = false)
public abstract class NavigationPathfindingMixin {

    /** {@code Navigation.search(double, double, boolean, ArrayList, StationTest)} 的完整描述符。 */
    @Unique
    private static final String HEIGHTFIX_SEARCH =
            "search(DDZLjava/util/ArrayList;Lcom/simibubi/create/content/trains/entity/Navigation$StationTest;)V";

    @Unique
    private static final String HEIGHTFIX_TARGET_TYPES =
            "Lcom/simibubi/create/content/trains/bogey/AbstractBogeyBlock;"
                    + "getValidPathfindingTypes(Lcom/simibubi/create/content/trains/bogey/BogeyStyle;)Ljava/util/Set;";

    @Unique
    private static final Logger HEIGHTFIX_LOG = LoggerFactory.getLogger("HeightFix");

    @Unique
    private static boolean heightfix$pathLogged;

    /**
     * 包裹 {@code search} 里每一处 {@code getValidPathfindingTypes} 调用：
     * 先让原方法算出集合（原样执行），再把 Hexie 的轨道类型并进去。
     */
    @WrapOperation(method = HEIGHTFIX_SEARCH, remap = false,
            at = @At(value = "INVOKE", target = HEIGHTFIX_TARGET_TYPES))
    private static Set<TrackMaterial.TrackType> heightfix$extend(AbstractBogeyBlock<?> block, BogeyStyle style,
                                                                 Operation<Set<TrackMaterial.TrackType>> original) {
        return heightfix$extendSet(original.call(block, style), style);
    }

    /**
     * 把 Hexie 的轨道类型并入某个转向架给出的可寻路集合。
     *
     * <p>返回新集合而非原地修改：Create 的默认实现返回 {@code ImmutableSet}。</p>
     */
    @Unique
    private static Set<TrackMaterial.TrackType> heightfix$extendSet(Set<TrackMaterial.TrackType> original,
                                                                    BogeyStyle style) {
        if (original == null) {
            return null;
        }
        Set<TrackMaterial.TrackType> hexieTypes = HexieTrackTypes.all();
        if (hexieTypes.isEmpty() || original.containsAll(hexieTypes)) {
            return original;
        }
        Set<TrackMaterial.TrackType> extended = new LinkedHashSet<>(original);
        extended.addAll(hexieTypes);
        if (!heightfix$pathLogged) {
            heightfix$pathLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已把 Hexie 轨道类型并入寻路集合：{} + {}（转向架 {}）"
                            + "—— 时刻表与自动驾驶可规划 Hexie 轨道",
                    original, hexieTypes, style == null ? "?" : style.id);
        }
        return extended;
    }
}
