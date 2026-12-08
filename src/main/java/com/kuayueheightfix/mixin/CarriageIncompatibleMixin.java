package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.ReverseCompatibility;
import com.kuayueheightfix.config.KuayueHeightConfig;
import com.simibubi.create.content.trains.entity.Carriage;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 放宽 Hexie 列车在 Kuayue 轨道上的「不兼容轨道」判定。
 *
 * <p>原生 {@code Carriage.isOnIncompatibleTrack()} 是 {@code 前端 || 后端} 的短路表达式，
 * 只查一端就会漏掉另一端。本注入在 RETURN 处用 {@link ReverseCompatibility} 逐端复算，
 * 只有「被判不兼容的端确实压在目标轨道上」才改判；任何未知状态都保持原生结果。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Carriage", remap = false)
public abstract class CarriageIncompatibleMixin {

    @Unique
    private static final Logger HEIGHTFIX$LOG = LoggerFactory.getLogger("HeightFix");

    @Unique
    private static boolean heightfix$loggedRelax;

    @Inject(method = "isOnIncompatibleTrack", at = @At("RETURN"), cancellable = true)
    private void heightfix$relaxOnTargetTrack(CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue())) {
            return;
        }
        if (!KuayueHeightConfig.relaxIncompatible()) {
            return;
        }

        Carriage self = (Carriage) (Object) this;
        ReverseCompatibility.Decision decision = ReverseCompatibility.decide(self);
        if (decision != ReverseCompatibility.Decision.RELAX) {
            return;
        }

        cir.setReturnValue(Boolean.FALSE);
        if (!heightfix$loggedRelax) {
            heightfix$loggedRelax = true;
            HEIGHTFIX$LOG.info("[HeightFix/Reverse/Bogie] 已放宽 {} 轨道的不兼容判定；车厢={}",
                    KuayueHeightConfig.trackNamespace(), heightfix$describe(self));
        }
    }

    @Unique
    private static String heightfix$describe(Carriage carriage) {
        ResourceLocation leading = com.kuayueheightfix.compat.TrackSampler.typeId(carriage, true);
        ResourceLocation trailing = com.kuayueheightfix.compat.TrackSampler.typeId(carriage, false);
        return "前轨道=" + leading + "，后轨道=" + trailing
                + "，前不兼容=" + ReverseCompatibility.nativeIncompatible(carriage, true)
                + "，后不兼容=" + ReverseCompatibility.nativeIncompatible(carriage, false);
    }
}
