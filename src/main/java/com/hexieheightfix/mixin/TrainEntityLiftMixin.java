package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.TrainLift;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 列车实体抬升 Mixin —— 解决「Kuayue / Create 列车在 Hexie 轨道上陷进钢轨」。
 *
 * <p><b>为什么改这里（字节码实证）：</b>Create 6.0.10 里车厢实体真正的摆放位置由</p>
 * <pre>
 * // Carriage$DimensionalCarriageEntity.alignEntity(CarriageContraptionEntity)
 * 279: aload_1
 * 280: aload_0
 * 281: getfield  positionAnchor : Lnet/minecraft/world/phys/Vec3;
 * 284: invokevirtual CarriageContraptionEntity.setPos:(Lnet/minecraft/world/phys/Vec3;)V
 * </pre>
 * <p>完成 —— 整个方法只有 <b>1 处</b> {@code setPos} 调用，且位置来自
 * {@code positionAnchor}（由轨道曲线算出，不含轨道模型高度）。</p>
 *
 * <p><b>为什么在方法尾部 {@code @Inject} 不行：</b>{@code alignEntity} 在服务端的部分分支里
 * 可能<b>不</b>执行 {@code setPos}（例如远处区块时提前返回）。若在方法尾部无条件
 * {@code position += lift}，那些 tick 会基于「上一次已抬升的位置」再抬一次，
 * 造成<b>逐 tick 累加</b>。必须只替换传入 {@code setPos} 的参数。</p>
 *
 * <p><b>为什么用 {@code @WrapOperation} 而不是 {@code @Redirect}（v1.0.1 改动）：</b>
 * 姊妹模组 KuayueHeightFix 需要在同一处对同一调用做反方向偏移。Mixin 的
 * {@code @Redirect} 在同一字节码指令上是<b>互斥</b>的（两个重定向器会冲突），
 * 而 MixinExtras 的 {@code @WrapOperation} 可以链式叠加，多个模组各自包一层、
 * 互不干扰。语义等价：都是替换「传给 setPos 的 Vec3」。</p>
 *
 * <p><b>安全边界：</b>只在 {@link TrainLift#adjust} 判定「位于 Hexie 轨道 + 转向架非 Hexie」时
 * 才加偏移；其余情况原样返回，完全不干预 Create 原有行为。</p>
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
    private static void heightfix$liftEntityPosition(CarriageContraptionEntity entity, Vec3 pos,
                                                     Operation<Void> original) {
        original.call(entity, TrainLift.adjust(entity.getCarriage(), pos));
    }
}
