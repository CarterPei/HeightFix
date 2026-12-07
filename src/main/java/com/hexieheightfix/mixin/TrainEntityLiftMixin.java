package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.TrainLift;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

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
