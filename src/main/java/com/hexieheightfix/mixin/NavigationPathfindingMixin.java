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

@Mixin(targets = "com.simibubi.create.content.trains.entity.Navigation", remap = false)
public abstract class NavigationPathfindingMixin {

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

    @WrapOperation(method = HEIGHTFIX_SEARCH, remap = false,
            at = @At(value = "INVOKE", target = HEIGHTFIX_TARGET_TYPES))
    private static Set<TrackMaterial.TrackType> heightfix$extend(AbstractBogeyBlock<?> block, BogeyStyle style,
                                                                 Operation<Set<TrackMaterial.TrackType>> original) {
        return heightfix$extendSet(original.call(block, style), style);
    }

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
