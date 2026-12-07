package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.HeightCompensation;
import com.simibubi.create.content.trains.track.TrackMaterial;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "willow.train.hexie.compat.create.track.CreateRailwayBackend", remap = false)
public abstract class TrackHeightMixin {

    @Inject(
            method = "surfaceHeight(Lcom/simibubi/create/content/trains/track/TrackMaterial;)D",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private static void heightfix$compensateSurfaceHeight(TrackMaterial material,
                                                          CallbackInfoReturnable<Double> cir) {

        if (material == null || material.trackType == null || material.trackType.id == null
                || !"hexie".equals(material.trackType.id.getNamespace())) {
            return;
        }
        double offset = HeightCompensation.offsetMeters();
        if (offset == 0.0D) {
            return;
        }
        double original = cir.getReturnValue();
        double adjusted = Math.max(0.0D, original - offset);
        cir.setReturnValue(adjusted);
        HeightCompensation.logAppliedOnce(material.id, original, adjusted, offset);
    }
}
