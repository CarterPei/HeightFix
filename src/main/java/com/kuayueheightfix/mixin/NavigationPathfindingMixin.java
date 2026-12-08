package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.KuayueTrackTypes;
import com.kuayueheightfix.config.KuayueHeightConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.track.TrackMaterial;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 让 Hexie 列车的可寻路类型集合包含目标轨道类型。
 *
 * <p>{@code Navigation.search(double, double, boolean, ArrayList, StationTest)} 里有 3 处
 * {@code AbstractBogeyBlock.getValidPathfindingTypes(BogeyStyle)} 调用（偏移 86 / 116 / 151），
 * 原生实现是 {@code ImmutableSet.of(getTrackType(style))}，而 Hexie 的 {@code getTrackType}
 * 是 final、固定返回 {@code hexie:standard}，因此寻路永远规划不到 Kuayue 轨道。</p>
 *
 * <p>只对 Hexie 转向架扩充，Create / Kuayue 自家转向架的集合保持原样。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Navigation", remap = false)
public abstract class NavigationPathfindingMixin {

    @WrapOperation(
            method = "search(DDZLjava/util/ArrayList;Lcom/simibubi/create/content/trains/entity/Navigation$StationTest;)V",
            remap = false,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/simibubi/create/content/trains/bogey/AbstractBogeyBlock;"
                            + "getValidPathfindingTypes(Lcom/simibubi/create/content/trains/bogey/BogeyStyle;)Ljava/util/Set;"
            )
    )
    private static Set<TrackMaterial.TrackType> heightfix$extendPathfinding(
            AbstractBogeyBlock<?> block, BogeyStyle style, Operation<Set<TrackMaterial.TrackType>> original) {
        Set<TrackMaterial.TrackType> types = original.call(block, style);
        if (types == null || types.isEmpty()) {
            return types;
        }
        if (!KuayueHeightConfig.extendPathfinding() || !KuayueTrackTypes.isHexieStyle(style)) {
            return types;
        }
        Set<TrackMaterial.TrackType> target = KuayueTrackTypes.allowed();
        if (target.isEmpty() || types.containsAll(target)) {
            return types;
        }
        Set<TrackMaterial.TrackType> extended = new LinkedHashSet<>(types);
        extended.addAll(target);
        return extended;
    }
}
