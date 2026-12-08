package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.RelocationGuard;
import com.simibubi.create.content.trains.entity.TrainRelocationPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * 在 Create 处理迁移包的最前面拦截「Hexie 车辆迁往非 Hexie 轨道」。
 *
 * <p>必须在 HEAD 取消：Create 的 {@code handle} 会先调 {@code TrainRelocator.relocate}，
 * 成功即给客户端发 {@code train.relocate.success}，而 Hexie 车辆层随后无法重绑路线，
 * 结果就是「提示成功但实体没动」。</p>
 */
@Mixin(value = TrainRelocationPacket.class, remap = false)
public abstract class TrainRelocationGuardMixin {

    @Shadow
    public abstract UUID trainId();

    @Shadow
    public abstract BlockPos pos();

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private void heightfix$guardHexieVehicle(ServerPlayer player, CallbackInfo ci) {
        if (RelocationGuard.blockUnsupportedRelocation(player, trainId(), pos())) {
            ci.cancel();
        }
    }
}
