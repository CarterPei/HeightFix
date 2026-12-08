package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 牵引力探针（只读，不改任何状态）。
 *
 * <p>字节码核实：{@code BogeyDefinition.availableTractionN(speed, wheelMultiplier)} 的第一个
 * 分支是 {@code parameters.tractionPowerW() == 0 → return 0}。也就是说拖拉机的（无动力）
 * 转向架无论推多少杆都不会产生牵引力，而这条分支不打任何日志——列车就静止在原地，
 * 表现正是「驾驶台推杆不动」，而 Create 驾驶台走的是 {@code speedForConsist} 直接写速度，
 * 完全绕开牵引力，所以同一条车用 Create 驾驶台能动。</p>
 *
 * <p>这条探针把转向架型号、参数里的牵引力/功率、以及最终可用牵引并排打出来。</p>
 */
@Mixin(targets = "willow.train.hexie.vehicle.runtime.BogeyDefinition", remap = false)
public abstract class HexieTractionDiagMixin {

    @Inject(
            method = "availableTractionN(DD)D",
            at = @At("RETURN"),
            remap = false
    )
    private void heightfix$logTraction(double speed, double multiplier, CallbackInfoReturnable<Double> cir) {
        Double available = cir.getReturnValue();
        RouteDiag.traction(this, speed, multiplier, available == null ? Double.NaN : available);
    }
}
