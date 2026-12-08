package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.ForeignTrackBridge;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 第三处：转向架通行白名单。
 *
 * <p>调用链：{@code VehicleConstraintSolver} → {@code TrackRoute.allowsBogeyTravel} →
 * {@code TrackGeometryView.allowsBogey} → {@code CreateRouteGeometry$BoundGeometry.allowsBogey}
 * → {@code BogeyRailwayRegistry.allows(bogeyId, materialId)}。注册表按转向架 id 存「允许的铁路材质集合」，
 * 材质不在集合内时返回 false，约束求解随即抛 {@code ConstraintFailure}，运动更新整帧失败。</p>
 *
 * <p>这里只对目标轨道材质放行，不影响 Hexie 转向架在自身／Create 轨道上的既有约束。</p>
 */
@Mixin(targets = "willow.train.hexie.core.api.railway.BogeyRailwayRegistry", remap = false)
public abstract class BogeyRailwayRegistryAllowsMixin {

    @Inject(
            method = "allows(Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void heightfix$allowBogeyOnBridgedTrack(String bogeyId, ResourceLocation trackId,
                                                           CallbackInfoReturnable<Boolean> cir) {
        if (!ForeignTrackBridge.enabled() || !ForeignTrackBridge.allowsBogeyTravel()) {
            return;
        }
        if (!ForeignTrackBridge.isBridgedTypeId(trackId)) {
            return;
        }
        ForeignTrackBridge.logOnce("bogey",
                "[HeightFix/Bridge] 转向架白名单已放行：{} 可在 {} 上通行",
                bogeyId, trackId);
        cir.setReturnValue(true);
    }
}
