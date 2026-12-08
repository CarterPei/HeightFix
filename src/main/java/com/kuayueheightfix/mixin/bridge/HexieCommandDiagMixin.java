package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import willow.train.hexie.core.api.traincontrol.TrainCommand;

import java.util.UUID;

/**
 * 物理层指令探针（只读，不改任何状态）。
 *
 * <p>「Hexie 驾驶台推杆不动」走到物理层只剩两种可能：指令没到，或指令到了没有牵引力。
 * 这条探针钉在 {@code VehicleRuntime.controlsForConsist} 入口——驾驶台的
 * {@code applyControls} 最终就是通过它把 {@code TrainCommand} 写进每个车厢的 controls 表。
 * 只要这里打出 throttle &gt; 0，就说明杆的位移已经成功进入物理层。</p>
 *
 * <p>入参类型必须是 {@code TrainCommand} 本尊：Mixin 校验处理器的描述符要与目标方法逐字相符，
 * 写成 {@code Object} 会在 APPLY 阶段抛 {@code InvalidInjectionException} 并崩游戏
 * （1.2.6-alpha 的实机崩溃就是这么来的）。{@code build/libs/hexie.jar} 已在编译 classpath 上，
 * 可以直接引用。</p>
 */
@Mixin(targets = "willow.train.hexie.vehicle.runtime.VehicleRuntime", remap = false)
public abstract class HexieCommandDiagMixin {

    @Inject(
            method = "controlsForConsist(Ljava/util/UUID;Lwillow/train/hexie/core/api/traincontrol/TrainCommand;)V",
            at = @At("HEAD"),
            remap = false
    )
    private void heightfix$logCommand(UUID carriage, TrainCommand command, CallbackInfo ci) {
        RouteDiag.command(carriage, command);
    }
}
