package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import com.simibubi.create.content.trains.entity.Train;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hexie 路线预览探针（只读）。
 *
 * <p>{@code CreateWaypointSupport.preview(Train)} 会静默吞掉 {@code RouteInvalidException}
 * 与 {@code IllegalArgumentException} 并返回 null；上层 {@code CreateAutomaticRouteData.observe}
 * 拿到 null 就判「自动不可用」，车原地不动。这里把 null / 站点 / 段数 / 阻塞打出来。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.signal.CreateWaypointSupport", remap = false)
public abstract class HexiePreviewDiagMixin {

    @Inject(
            method = "preview(Lcom/simibubi/create/content/trains/entity/Train;)"
                    + "Lwillow/train/hexie/compat/create/signal/CreateWaypointSupport$Preview;",
            at = @At("RETURN"),
            remap = false
    )
    private static void heightfix$logPreview(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewResult(train, cir.getReturnValue());
    }

    /**
     * {@code buildPreview} 自身的返回探针：用来二分「提前 return null」与「抛异常被吞」。
     *
     * <p>它是 {@code preview} 里唯一被 try 包住的调用；只要本方法没被打印，
     * 就说明 {@code RouteInvalidException} / {@code IllegalArgumentException} 是在它内部抛出的。</p>
     */
    @Inject(
            method = "buildPreview(Lcom/simibubi/create/content/trains/entity/Train;)"
                    + "Lwillow/train/hexie/compat/create/signal/CreateWaypointSupport$Preview;",
            at = @At("RETURN"),
            remap = false
    )
    private static void heightfix$logBuildPreview(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewBuilt(train, cir.getReturnValue());
    }
}
