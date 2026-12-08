package com.kuayueheightfix.compat;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;

/**
 * 车厢两端的轨道采样。返回 {@code null} 表示「无法确定」，调用方必须按不处理对待，
 * 不得把未知当成兼容。
 */
public final class TrackSampler {

    private TrackSampler() {
    }

    public static ResourceLocation typeId(Carriage carriage, boolean leading) {
        if (carriage == null) {
            return null;
        }
        TravellingPoint point;
        try {
            point = leading ? carriage.getLeadingPoint() : carriage.getTrailingPoint();
        } catch (IllegalStateException notReady) {
            return null;
        }
        if (point == null) {
            return null;
        }
        TrackEdge edge = point.edge;
        if (edge == null) {
            return null;
        }
        TrackMaterial material = edge.getTrackMaterial();
        if (material == null || material.trackType == null) {
            return null;
        }
        return material.trackType.id;
    }

    public static TrackFamily family(Carriage carriage, boolean leading, String targetNamespace) {
        return TrackFamily.of(typeId(carriage, leading), targetNamespace);
    }

    public static boolean onTarget(Carriage carriage, boolean leading, String targetNamespace) {
        return family(carriage, leading, targetNamespace) == TrackFamily.KUAYUE;
    }
}
