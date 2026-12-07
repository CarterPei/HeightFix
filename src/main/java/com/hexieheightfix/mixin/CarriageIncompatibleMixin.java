package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.TrainLift;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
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

@Mixin(targets = "com.simibubi.create.content.trains.entity.Carriage", remap = false)
public abstract class CarriageIncompatibleMixin {

    @Unique
    private static final Logger HEIGHTFIX_LOG = LoggerFactory.getLogger("HeightFix");

    @Unique
    private static boolean heightfix$loggedCarriage;

    @Unique
    private static boolean heightfix$loggedDiagnostic;

    @Inject(method = "isOnIncompatibleTrack", at = @At("RETURN"), cancellable = true)
    private void heightfix$allowHexieTrack(CallbackInfoReturnable<Boolean> cir) {
        Boolean verdict = cir.getReturnValue();
        if (verdict == null || !verdict.booleanValue()) {
            return;
        }
        Carriage self = (Carriage) (Object) this;
        boolean leadingBad = heightfix$endIncompatible(self, true);
        boolean trailingBad = heightfix$endIncompatible(self, false);
        if (!leadingBad && !trailingBad) {

            return;
        }
        if (leadingBad && !TrainLift.isOnHexieTrackEnd(self, true)) {
            return;
        }
        if (trailingBad && !TrainLift.isOnHexieTrackEnd(self, false)) {
            return;
        }
        cir.setReturnValue(Boolean.FALSE);
        if (!heightfix$loggedCarriage) {
            heightfix$loggedCarriage = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已放宽 Hexie 轨道的不兼容判定（Carriage 层）：{}"
                            + "—— 列车不再被每 tick 清零速度（转向架 {}，前={} 后={}）",
                    heightfix$describe(self), heightfix$bogeyStyle(self), leadingBad, trailingBad);
        }
        if (!heightfix$loggedDiagnostic) {
            heightfix$loggedDiagnostic = true;
            HEIGHTFIX_LOG.info("[HeightFix] 判定放宽明细：{}", heightfix$describe(self));
        }
    }

    @Unique
    private static boolean heightfix$endIncompatible(Carriage carriage, boolean leading) {
        try {
            CarriageBogey bogey = leading ? carriage.leadingBogey() : carriage.trailingBogey();
            if (bogey == null) {
                return false;
            }
            AbstractBogeyBlock<?> type = ((CarriageBogeyAccessor) (Object) bogey).heightfix$getType();
            if (type == null) {
                return false;
            }
            return type.isOnIncompatibleTrack(carriage, leading);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Unique
    private static String heightfix$describe(Carriage carriage) {
        try {
            TravellingPoint leading = carriage.getLeadingPoint();
            TrackEdge edge = leading == null ? null : leading.edge;
            TrackMaterial material = edge == null ? null : edge.getTrackMaterial();
            if (material == null) {
                return "轨道材质=<空>";
            }
            return "轨道材质=" + material.id
                    + " 轨道类型=" + (material.trackType == null ? "?" : material.trackType.id);
        } catch (Throwable failure) {
            return "读取失败:" + failure;
        }
    }

    @Unique
    private static String heightfix$bogeyStyle(Carriage carriage) {
        try {
            if (carriage.leadingBogey() == null || carriage.leadingBogey().getStyle() == null) {
                return "?";
            }
            ResourceLocation id = carriage.leadingBogey().getStyle().id;
            return id == null ? "?" : id.toString();
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
