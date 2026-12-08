package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.TrainLift;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 车厢实体位置修正。
 *
 * <p>注入点：{@code Carriage$DimensionalCarriageEntity.alignEntity} 中唯一一处
 * {@code setPos(positionAnchor)}（Create 6.0.10 字节码偏移 284）。这是实体摆放的位置来源，
 * 在此处一次性施加偏移，不会逐 tick 累加。</p>
 *
 * <p>不用 {@code @Inject(TAIL)}：服务端分支存在提前返回，方法尾部修改会基于「已修正的位置」
 * 再修正一次。用 {@code @WrapOperation} 而非 {@code @Redirect}：正向模块在同一指令上做另一个
 * 方向的修正，{@code @Redirect} 互斥、{@code @WrapOperation} 可链式叠加。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Carriage$DimensionalCarriageEntity",
        remap = false)
public abstract class TrainEntityLiftMixin {

    @WrapOperation(
            method = "alignEntity",
            remap = false,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/simibubi/create/content/trains/entity/CarriageContraptionEntity;"
                            + "setPos(Lnet/minecraft/world/phys/Vec3;)V"
            )
    )
    private static void heightfix$adjustEntityPosition(CarriageContraptionEntity entity, Vec3 pos,
                                                       Operation<Void> original) {
        original.call(entity, TrainLift.adjust(entity.getCarriage(), pos));
    }
}
