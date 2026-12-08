package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.ForeignTrackBridge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 第一道闸门：Hexie 的材质表。
 *
 * <p>{@code CreateRailwayBackend.supports(TrackMaterial)} 的原实现是
 * {@code DEFINITIONS.containsKey(material)} —— 只为 Hexie 自己注册的材质返回 true。
 * 它同时是 {@code CreateRouteBinding.isOwnTrack(TrackEdge)} 的唯一依赖，而
 * {@code isOwnTrack} 又是路线行走 {@code extend} 与 {@code CreateRouteMerge} 的截断条件。
 * 因此这一处放行即可同时打开「材质表」与「路线构建」两层。</p>
 *
 * <p>另一处直接调用在 {@code CreateTrackGeometry} 构造器：不通过就抛
 * {@code Not a HeXie track edge}，几何无法生成，这也是「提示迁移成功但实体不动」的
 * 直接原因之一。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.track.CreateRailwayBackend", remap = false)
public abstract class CreateRailwayBackendSupportsMixin {

    @Inject(
            method = "supports(Lcom/simibubi/create/content/trains/track/TrackMaterial;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void heightfix$allowBridgedMaterial(TrackMaterial material,
                                                      CallbackInfoReturnable<Boolean> cir) {
        if (!ForeignTrackBridge.enabled() || !ForeignTrackBridge.isBridgedMaterial(material)) {
            return;
        }
        ForeignTrackBridge.logOnce("supports",
                "[HeightFix/Bridge] 材质表已放行目标轨道：{}（supports → true，路线/几何闸门同时打开）",
                material.trackType != null && material.trackType.id != null
                        ? material.trackType.id.toString()
                        : String.valueOf(material.id));
        cir.setReturnValue(true);
    }
}
