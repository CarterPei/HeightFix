package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.TrainLift;
import com.kuayueheightfix.config.KuayueHeightConfig;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 在「车厢」层放宽不兼容轨道判定 —— 解决 Hexie 列车在 Kuayue 轨道上「爬行」。
 *
 * <h2>问题（字节码实证）</h2>
 * <p>{@code AbstractBogeyBlock.isOnIncompatibleTrack(Carriage, boolean)} 的核心只有两条指令：</p>
 * <pre>
 * 54: getfield  TrackMaterial.trackType
 * 60: invokevirtual getTrackType(BogeyStyle)
 * 63: if_acmpeq 70          // 引用相等 = 兼容；不等 = 不兼容
 * </pre>
 * <p>而 Hexie 的 5 个转向架类（{@code CRHBogeyBlock}、{@code HXStandardBogeyBlock}、
 * {@code DF11GBogeyBlock}、{@code SS7DBogeyBlock}、{@code RegisteredBogeyBlock}）
 * <b>都没有覆写</b>这个方法，{@code HexieBogeyBlock.getTrackType} 又是 {@code final}、
 * 固定返回 {@code hexie:standard}，所以 Hexie 列车一旦驶上 Kuayue 轨道：</p>
 * <pre>
 * flag = carriage.blocked || carriage.isOnIncompatibleTrack();   // Train.tick
 * if (flag) { speed = 0; navigation.cancelNavigation(); status.endOfTrack(); }
 * </pre>
 * <p>每 tick 速度被清零，表现就是「只能缓慢移动 / 一给油就被按住」。</p>
 *
 * <h2>注入点</h2>
 * <p>{@code Carriage.isOnIncompatibleTrack()}（无参）是 {@code Train.tick} 的唯一直接入口，
 * 且不被任何模组覆写。它内部只是把两端分别交给具体转向架实现：</p>
 * <pre>
 * leadingBogey().type.isOnIncompatibleTrack(carriage, true)  ||  trailingBogey().type.isOnIncompatibleTrack(carriage, false)
 * </pre>
 * <p>在这一层放宽，可同时覆盖 Create / Kuayue / Hexie / Railways 所有转向架实现，
 * 无需为第三方类逐个硬编码 Mixin。</p>
 *
 * <p><b>逐端复算</b>：只有「被判不兼容的那一端」确实压在目标轨道上时才放宽，
 * 因此「Hexie 列车开到 Create 原版轨道上」仍会被正常判定为不兼容（不放行错误行为）。</p>
 *
 * <p><b>与 HeightFix 共存</b>：两个模组都在此注入 {@code @Inject(RETURN, cancellable)}。
 * 注入是叠加的，不是替换：谁先把返回值改成 {@code false}，另一方看到已是 {@code false}
 * 就直接返回，因此可以同时安装、互不冲突。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Carriage", remap = false)
public abstract class CarriageIncompatibleMixin {

    @Unique
    private static final Logger KUAYUEFIX_LOG = LoggerFactory.getLogger("KuayueHeightFix");

    @Unique
    private static boolean kuayuefix$loggedCarriage;

    @Unique
    private static boolean kuayuefix$loggedDiagnostic;

    @Inject(method = "isOnIncompatibleTrack", at = @At("RETURN"), cancellable = true)
    private void kuayuefix$allowTargetTrack(CallbackInfoReturnable<Boolean> cir) {
        Boolean verdict = cir.getReturnValue();
        if (verdict == null || !verdict.booleanValue()) {
            return;
        }
        if (!KuayueHeightConfig.relaxIncompatible()) {
            return;
        }
        Carriage self = (Carriage) (Object) this;
        boolean leadingBad = kuayuefix$endIncompatible(self, true);
        boolean trailingBad = kuayuefix$endIncompatible(self, false);
        if (!leadingBad && !trailingBad) {
            // 返回值与逐端结果不一致（被其他模组整体改判）：不处理，避免误放行
            return;
        }
        if (leadingBad && !TrainLift.isOnTargetTrackEnd(self, true)) {
            return;
        }
        if (trailingBad && !TrainLift.isOnTargetTrackEnd(self, false)) {
            return;
        }
        cir.setReturnValue(Boolean.FALSE);
        if (!kuayuefix$loggedCarriage) {
            kuayuefix$loggedCarriage = true;
            KUAYUEFIX_LOG.info("[KuayueHeightFix] 已放宽 {} 轨道的不兼容判定（Carriage 层）：{}"
                            + "—— 列车不再被每 tick 清零速度（转向架 {}，前={} 后={}）",
                    KuayueHeightConfig.trackNamespace(), kuayuefix$describe(self),
                    kuayuefix$bogeyStyle(self), leadingBad, trailingBad);
        }
        if (!kuayuefix$loggedDiagnostic) {
            kuayuefix$loggedDiagnostic = true;
            KUAYUEFIX_LOG.info("[KuayueHeightFix] 判定放宽明细：{}", kuayuefix$describe(self));
        }
    }

    /** 复算某一端转向架的原生「不兼容」判定（调用 Create 自己的实现，不猜逻辑）。 */
    @Unique
    private static boolean kuayuefix$endIncompatible(Carriage carriage, boolean leading) {
        try {
            CarriageBogey bogey = leading ? carriage.leadingBogey() : carriage.trailingBogey();
            if (bogey == null) {
                return false;
            }
            AbstractBogeyBlock<?> type = ((CarriageBogeyAccessor) (Object) bogey).kuayuefix$getType();
            if (type == null) {
                return false;
            }
            return type.isOnIncompatibleTrack(carriage, leading);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Unique
    private static String kuayuefix$describe(Carriage carriage) {
        try {
            TravellingPoint leading = carriage.getLeadingPoint();
            TrackEdge edge = leading == null ? null : leading.edge;
            TrackMaterial material = edge == null ? null : edge.getTrackMaterial();
            if (material == null) {
                return "轨道材质=<空>";
            }
            return "轨道材质=" + material.id
                    + " 轨道类型=" + (material.trackType == null ? "?" : material.trackType.id);
        } catch (Throwable failure) {
            return "读取失败:" + failure;
        }
    }

    @Unique
    private static String kuayuefix$bogeyStyle(Carriage carriage) {
        try {
            if (carriage.leadingBogey() == null || carriage.leadingBogey().getStyle() == null) {
                return "?";
            }
            ResourceLocation id = carriage.leadingBogey().getStyle().id;
            return id == null ? "?" : id.toString();
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
