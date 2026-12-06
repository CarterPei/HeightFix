package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.KuayueTrackTypes;
import com.kuayueheightfix.config.KuayueHeightConfig;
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
 * 让「时刻表 / 自动驾驶」能把 Kuayue 轨道规划进路线（Hexie 列车方向）。
 *
 * <h2>问题（字节码实证，Create 6.0.10）</h2>
 * <pre>
 * // Navigation.search(double, double, boolean, ArrayList, StationTest)
 * types.addAll(首节车厢.leadingBogey().type.getValidPathfindingTypes(style));      // 偏移 86
 * types.retainAll(其余车厢.leadingBogey().type.getValidPathfindingTypes(style));    // 偏移 116
 * types.retainAll(其余车厢.trailingBogey().type.getValidPathfindingTypes(style));  // 偏移 151
 * if (types.isEmpty()) return;                                                     // 直接放弃
 * </pre>
 * <p>Hexie 的转向架没有覆写 {@code getValidPathfindingTypes}，走的是
 * {@code AbstractBogeyBlock} 的默认实现 {@code ImmutableSet.of(getTrackType(style))}，
 * 而 {@code HexieBogeyBlock.getTrackType} 是 {@code final}、永远返回 {@code hexie:standard}。
 * 于是集合里没有 {@code kuayue:*} → 时刻表与自动驾驶认为 Kuayue 轨道不可达。</p>
 *
 * <h2>注入点与方式</h2>
 * <p>{@code Navigation.search} 是所有寻路逻辑的唯一收口
 * （{@code findPathTo}、{@code findNearestApproachable} 都走它），一处覆盖全部转向架，
 * 不依赖任何第三方类名。</p>
 *
 * <p>用 MixinExtras 的 {@code @WrapOperation} 而不是 {@code @Redirect}：
 * 姊妹模组 HeightFix 需要在同一指令上并入 Hexie 轨道类型，{@code @Redirect} 在同一指令上互斥，
 * 而 {@code @WrapOperation} 可链式叠加 —— 两个模组各包一层，集合被依次扩充而不互相覆盖。
 * 一次声明覆盖全部 3 个调用点，不依赖 ordinal；Kuayue 增删调用次数也不会失效。</p>
 *
 * <p>扩充后仍走原有的交集语义：多车厢混编时依然要求每节车厢都认可 Kuayue 轨道。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Navigation", remap = false)
public abstract class NavigationPathfindingMixin {

    /** {@code Navigation.search(double, double, boolean, ArrayList, StationTest)} 的完整描述符。 */
    @Unique
    private static final String KUAYUEFIX_SEARCH =
            "search(DDZLjava/util/ArrayList;Lcom/simibubi/create/content/trains/entity/Navigation$StationTest;)V";

    @Unique
    private static final String KUAYUEFIX_TARGET_TYPES =
            "Lcom/simibubi/create/content/trains/bogey/AbstractBogeyBlock;"
                    + "getValidPathfindingTypes(Lcom/simibubi/create/content/trains/bogey/BogeyStyle;)Ljava/util/Set;";

    @Unique
    private static final Logger KUAYUEFIX_LOG = LoggerFactory.getLogger("KuayueHeightFix");

    @Unique
    private static boolean kuayuefix$pathLogged;

    /**
     * 包裹 {@code search} 里每一处 {@code getValidPathfindingTypes} 调用：
     * 先执行原方法，再把 Kuayue 的轨道类型并进返回值。
     */
    @WrapOperation(method = KUAYUEFIX_SEARCH, remap = false,
            at = @At(value = "INVOKE", target = KUAYUEFIX_TARGET_TYPES))
    private static Set<TrackMaterial.TrackType> kuayuefix$extend(AbstractBogeyBlock<?> block, BogeyStyle style,
                                                                 Operation<Set<TrackMaterial.TrackType>> original) {
        Set<TrackMaterial.TrackType> types = original.call(block, style);
        if (types == null || !KuayueHeightConfig.extendPathfinding()) {
            return types;
        }
        Set<TrackMaterial.TrackType> target = KuayueTrackTypes.all();
        if (target.isEmpty() || types.containsAll(target)) {
            return types;
        }
        Set<TrackMaterial.TrackType> extended = new LinkedHashSet<>(types);
        extended.addAll(target);
        if (!kuayuefix$pathLogged) {
            kuayuefix$pathLogged = true;
            KUAYUEFIX_LOG.info("[KuayueHeightFix] 已把 {} 轨道类型并入寻路集合：{} + {}（转向架 {}）"
                            + "—— 时刻表与自动驾驶可规划 Kuayue 轨道",
                    KuayueHeightConfig.trackNamespace(), types, target, style == null ? "?" : style.id);
        }
        return extended;
    }
}
