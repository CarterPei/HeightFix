package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hexie 车辆运动的每 tick 探针（只读，不改任何状态）。
 *
 * <p>「Hexie 自带驾驶台推杆车不动」和执行路径上的四个环节有关，任何一环断了都不会有位移，
 * 而 Hexie 全链路静默：</p>
 *
 * <ol>
 *   <li>{@code CompatibilityTrain.bridge} → {@code motion} 是否建起来了；</li>
 *   <li>{@code motion.runtime} / {@code motion.route} 是否为 null（路线重绑失败的典型表现）；</li>
 *   <li>{@code motion.lastMotionFailure} 上一次失败原因；</li>
 *   <li>{@code bridge.motionPausedCarriages()} 被 STALL 清零的车厢集合；</li>
 *   <li>{@code motion.cabControl} 的启用 / 手动 / 控制源（后端自动控制会压住驾驶台）。</li>
 * </ol>
 *
 * <p>注入点在 {@code tick} 末尾，此时本 tick 的求解已经结束，读数即玩家看到的实际状态。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.motion.CompatibilityTrain", remap = false)
public abstract class HexieMotionDiagMixin {

    @Inject(
            method = "tick(Lnet/minecraft/world/level/Level;)V",
            at = @At("RETURN"),
            remap = false
    )
    private void heightfix$logMotion(Level level, CallbackInfo ci) {
        RouteDiag.motion(this);
    }
}
