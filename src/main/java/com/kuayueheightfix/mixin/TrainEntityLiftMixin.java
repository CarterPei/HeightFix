package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.TrainLift;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 列车实体高度修正 Mixin —— 解决「Hexie 列车在 Kuayue 轨道上悬空」。
 *
 * <p><b>注入点（字节码实证）</b>：Create 6.0.10 里车厢实体真正的摆放位置由
 * {@code Carriage$DimensionalCarriageEntity.alignEntity(CarriageContraptionEntity)}
 * 里的唯一一处调用完成：</p>
 * <pre>
 * 279: aload_1
 * 280: aload_0
 * 281: getfield  positionAnchor : Lnet/minecraft/world/phys/Vec3;   // 由轨道曲线算出
 * 284: invokevirtual CarriageContraptionEntity.setPos:(Lnet/minecraft/world/phys/Vec3;)V
 * </pre>
 *
 * <p><b>为什么不用 {@code @Inject(TAIL)}</b>：服务端部分分支不执行 {@code setPos}（远处区块提前返回），
 * 在方法尾部修改位置会基于「上一次已修正的位置」再修一次，导致逐 tick 累加。</p>
 *
 * <p><b>为什么用 {@code @WrapOperation} 而不是 {@code @Redirect}</b>：姊妹模组 HeightFix
 * 在同一处做反方向偏移；{@code @Redirect} 在同一字节码指令上互斥，{@code @WrapOperation}
 * 可以链式叠加。两者判据互斥（一边只处理「Kuayue 轨道 + Hexie 转向架」，
 * 另一边只处理「Hexie 轨道 + 非 Hexie 转向架」），不会重复施加。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Carriage$DimensionalCarriageEntity",
        remap = false)
public abstract class TrainEntityLiftMixin {

    @WrapOperation(
            method = "alignEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/simibubi/create/content/trains/entity/CarriageContraptionEntity;"
                            + "setPos(Lnet/minecraft/world/phys/Vec3;)V"
            ),
            remap = false
    )
    private static void kuayuefix$adjustEntityPosition(CarriageContraptionEntity entity, Vec3 pos,
                                                       Operation<Void> original) {
        original.call(entity, TrainLift.adjust(entity.getCarriage(), pos));
    }
}
