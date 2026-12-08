package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.ForeignTrackBridge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 第二处：轨面高度。
 *
 * <p>原始实现对未注册材质一律返回 {@code 0.75}，也就是 Hexie 自己钢轨顶面的高度。
 * Hexie 的 {@code TrackRailSurface} / {@code CreateTrackGeometry.straightSection} 用它把
 * 轨面抬高到钢轨顶部，Kuayue 钢轨比 Hexie 低 0.375，必须按目标轨道实际高度返回，
 * 否则车厢整体高出 0.375 格。</p>
 *
 * <p>该值取自配置 {@code [measured_height] kuayueRailHeight}（默认 0.375），与
 * {@code entityLiftMeters} 的推导口径一致。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.track.CreateRailwayBackend", remap = false)
public abstract class CreateRailwayBackendSurfaceHeightMixin {

    @Inject(
            method = "surfaceHeight(Lcom/simibubi/create/content/trains/track/TrackMaterial;)D",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void heightfix$bridgedSurfaceHeight(TrackMaterial material,
                                                       CallbackInfoReturnable<Double> cir) {
        if (!ForeignTrackBridge.enabled() || !ForeignTrackBridge.isBridgedMaterial(material)) {
            return;
        }
        double height = ForeignTrackBridge.railSurfaceHeight();
        ForeignTrackBridge.logOnce("surface",
                "[HeightFix/Bridge] 轨面高度已接管：目标轨道 surfaceHeight → {} m（Hexie 原生默认 0.75）",
                String.format("%.4f", height));
        cir.setReturnValue(height);
    }
}
