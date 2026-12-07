package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.HexieTrackTypes;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

@Mixin(targets = "com.simibubi.create.content.trains.bogey.AbstractBogeyBlock", remap = false)
public abstract class BogeyCompatibilityMixin {

    @Unique
    private static final Logger HEIGHTFIX_LOG = LoggerFactory.getLogger("HeightFix");

    @Unique
    private static final String HEIGHTFIX_NAMESPACE = "hexie";

    @Unique
    private static boolean heightfix$compatLogged;

    @Unique
    private static boolean heightfix$pathLogged;

    @Unique
    private static boolean heightfix$diagLogged;

    @Inject(method = "isOnIncompatibleTrack", at = @At("RETURN"), cancellable = true)
    private void heightfix$treatHexieTrackAsCompatible(Carriage carriage, boolean leading,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (!heightfix$diagLogged) {
            heightfix$diagLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 兼容判定首次调用：{}（供核对 Hexie 轨道是否被判为不兼容）",
                    heightfix$describe(carriage, leading, cir.getReturnValue()));
        }
        if (!cir.getReturnValue().booleanValue()) {
            return;
        }
        TrackEdge edge = heightfix$edgeOf(carriage, leading);
        if (edge == null) {
            return;
        }
        TrackMaterial material = edge.getTrackMaterial();
        if (material == null || material.trackType == null) {
            return;
        }
        ResourceLocation typeId = material.trackType.id;
        if (typeId == null || !HEIGHTFIX_NAMESPACE.equals(typeId.getNamespace())) {
            return;
        }
        cir.setReturnValue(Boolean.FALSE);
        if (!heightfix$compatLogged) {
            heightfix$compatLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已放宽 Hexie 轨道的兼容判定：{} 在 {} 上不再被视为不兼容"
                            + "（Create/Kuayue 转向架可正常行驶）",
                    heightfix$bogeyStyle(carriage), typeId);
        }
    }

    @Inject(method = "getValidPathfindingTypes", at = @At("RETURN"), cancellable = true)
    private void heightfix$extendPathfindingTypes(BogeyStyle style,
                                                  CallbackInfoReturnable<Set<TrackMaterial.TrackType>> cir) {
        Set<TrackMaterial.TrackType> original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        Set<TrackMaterial.TrackType> hexieTypes = HexieTrackTypes.all();
        if (hexieTypes.isEmpty()) {
            return;
        }
        Set<TrackMaterial.TrackType> extended = null;
        for (TrackMaterial.TrackType type : hexieTypes) {
            if (original.contains(type)) {
                continue;
            }
            if (extended == null) {
                extended = new LinkedHashSet<>(original);
            }
            extended.add(type);
        }
        if (extended == null) {
            return;
        }
        cir.setReturnValue(Collections.unmodifiableSet(extended));
        if (!heightfix$pathLogged) {
            heightfix$pathLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已把 Hexie 轨道类型并入寻路集合：{} + {}（转向架 {}）",
                    original, hexieTypes, style == null ? "?" : style.id);
        }
    }

    @Unique
    private static TrackEdge heightfix$edgeOf(Carriage carriage, boolean leading) {
        if (carriage == null) {
            return null;
        }
        TravellingPoint point = leading ? carriage.getLeadingPoint() : carriage.getTrailingPoint();
        return point == null ? null : point.edge;
    }

    @Unique
    private static String heightfix$bogeyStyle(Carriage carriage) {
        try {
            if (carriage == null || carriage.leadingBogey() == null
                    || carriage.leadingBogey().getStyle() == null) {
                return "?";
            }
            ResourceLocation id = carriage.leadingBogey().getStyle().id;
            return id == null ? "?" : id.toString();
        } catch (Throwable ignored) {
            return "?";
        }
    }

    @Unique
    private static String heightfix$describe(Carriage carriage, boolean leading, Boolean verdict) {
        StringBuilder sb = new StringBuilder();
        sb.append("轨道");
        if (leading) {
            sb.append("前");
        } else {
            sb.append("后");
        }
        sb.append("端");
        try {
            TrackEdge edge = heightfix$edgeOf(carriage, leading);
            TrackMaterial material = edge == null ? null : edge.getTrackMaterial();
            if (material == null) {
                sb.append(" <无轨道>");
            } else {
                sb.append(" 材质=").append(material.id);
                sb.append(" 类型=").append(material.trackType == null ? "?" : material.trackType.id);
            }
            sb.append(" 转向架=").append(heightfix$bogeyStyle(carriage));
            sb.append(" 原判定=").append(verdict);
        } catch (Throwable failure) {
            sb.append(" <读取失败: ").append(failure).append('>');
        }
        return sb.toString();
    }
}
