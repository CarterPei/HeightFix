package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hexie 自动路线的两级判定探针（只读）。
 *
 * <p>{@code CreateAutomaticRouteData.reserve(...)} 负责信号预留，
 * {@code observe(...)} 负责在预留路线上采样；两者都返回 boolean，
 * 上层把它写进 {@code CompatibilityTrainStationState.automaticRouteAvailable}，
 * 为 false 时驾驶台的「自动」不可用、时刻表不会接管 —— 且全程无日志。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.signal.CreateAutomaticRouteData", remap = false)
public abstract class HexieAutoRouteDiagMixin {

    @Inject(
            method = "reserve(Lwillow/train/hexie/compat/create/motion/CompatibilityTrain;D"
                    + "Lwillow/train/hexie/compat/create/signal/CreateWaypointSupport$Preview;)Z",
            at = @At("RETURN"),
            remap = false
    )
    private static void heightfix$logReserve(CallbackInfoReturnable<Boolean> cir) {
        RouteDiag.autoRoute("信号预留", Boolean.TRUE.equals(cir.getReturnValue()));
    }

    @Inject(
            method = "observe(Lwillow/train/hexie/compat/create/motion/CompatibilityTrain;D"
                    + "Lwillow/train/hexie/compat/create/signal/CreateWaypointSupport$Preview;Z)Z",
            at = @At("RETURN"),
            remap = false
    )
    private static void heightfix$logObserve(CallbackInfoReturnable<Boolean> cir) {
        RouteDiag.autoRoute("自动路线数据", Boolean.TRUE.equals(cir.getReturnValue()));
    }
}
