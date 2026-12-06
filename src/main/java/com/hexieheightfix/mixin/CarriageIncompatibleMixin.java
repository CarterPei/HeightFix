package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.TrainLift;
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
 * 在「车厢」层放宽不兼容轨道判定 —— 解决 Kuayue 列车在 Hexie 轨道上「爬行」。
 *
 * <h2>为什么必须注入这里，而不能注入 AbstractBogeyBlock</h2>
 * <p>v0.3.1 曾在 {@code AbstractBogeyBlock.isOnIncompatibleTrack(Carriage, boolean)} 上注入，
 * 但实机日志里连诊断行都没出现 —— 因为 <b>Kuayue 把这两个方法都覆写了</b>：</p>
 * <pre>
 * // Kuayue  willow.train.kuayue.block.bogey.{carriage,loco}.*BogeyBlock —— 7 个类全部覆写
 * public Set&lt;TrackType&gt; getValidPathfindingTypes(BogeyStyle style) {
 *     return Set.of(getTrackType(style));          // 只有自家类型
 * }
 * public boolean isOnIncompatibleTrack(Carriage carriage, boolean leading) {
 *     ...
 *     return !getValidPathfindingTypes(bogey.getStyle())
 *             .contains(edge.getTrackMaterial().trackType);   // ← Set.contains，不是引用比较
 * }
 * </pre>
 * <p>于是 Hexie 的 {@code hexie:standard} 不在集合里 → 判定「不兼容」→ 每 tick 被
 * {@code Train.tick} 清零速度：</p>
 * <pre>
 * flag = carriage.blocked || carriage.isOnIncompatibleTrack();
 * if (flag) { speed = 0; navigation.cancelNavigation(); status.endOfTrack(); }
 * </pre>
 * <p>表现就是「能开上去，但只能爬行 / 一给油就被按住」。</p>
 *
 * <h2>注入点</h2>
 * <p>{@code Carriage.isOnIncompatibleTrack()}（<b>无参</b>）是 {@code Train.tick} 唯一直接调用的入口，
 * 且它本身不被任何模组覆写。它内部用 {@code leadingBogey().type} / {@code trailingBogey().type}
 * 调具体转向架实现：</p>
 * <pre>
 * 0: leadingBogey().type.isOnIncompatibleTrack(carriage, true)
 * 12: ifne 30            // 前转向架不兼容 → true
 * 15: trailingBogey().type.isOnIncompatibleTrack(carriage, false)
 * 27: ifeq 34
 * 30: iconst_1 / ireturn
 * </pre>
 * <p>因此在这一层放宽，可同时覆盖 Create / Kuayue / Railways / Hexie <b>所有</b>转向架实现，
 * 无需为每个第三方类硬编码 Mixin。</p>
 *
 * <p><b>只放宽判定</b>：不修改轨道、转向架、列车数据；判据仍是
 * {@code TrackMaterial.trackType.id} 的命名空间字符串，不依赖 Hexie 的类。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.Carriage", remap = false)
public abstract class CarriageIncompatibleMixin {

    @Unique
    private static final Logger HEIGHTFIX_LOG = LoggerFactory.getLogger("HeightFix");

    @Unique
    private static boolean heightfix$loggedCarriage;

    @Unique
    private static boolean heightfix$loggedDiagnostic;

    /**
     * 若判定为「不兼容」，且<b>所有被判不兼容的端</b>都压在 Hexie 轨道上，则改判为兼容。
     *
     * <p>v0.3.4 只查前端，导致「前端在 Hexie、后端在 Kuayue」的车厢仍被后端判为不兼容，
     * 在材质接缝处被清零速度。现改为逐端求值：任一不兼容端若并不在 Hexie 轨道上，
     * 就保持原判定，不放宽 —— 避免把「真的开在错误轨道上」也一并放行。</p>
     */
    @Inject(method = "isOnIncompatibleTrack", at = @At("RETURN"), cancellable = true)
    private void heightfix$allowHexieTrack(CallbackInfoReturnable<Boolean> cir) {
        Boolean verdict = cir.getReturnValue();
        if (verdict == null || !verdict.booleanValue()) {
            return;
        }
        Carriage self = (Carriage) (Object) this;
        boolean leadingBad = heightfix$endIncompatible(self, true);
        boolean trailingBad = heightfix$endIncompatible(self, false);
        if (!leadingBad && !trailingBad) {
            // 返回值与逐端结果不一致（被其他模组整体改判），不做任何处理
            return;
        }
        if (leadingBad && !TrainLift.isOnHexieTrackEnd(self, true)) {
            return;
        }
        if (trailingBad && !TrainLift.isOnHexieTrackEnd(self, false)) {
            return;
        }
        cir.setReturnValue(Boolean.FALSE);
        if (!heightfix$loggedCarriage) {
            heightfix$loggedCarriage = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已放宽 Hexie 轨道的不兼容判定（Carriage 层）：{}"
                            + "—— 列车不再被每 tick 清零速度（转向架 {}，前={} 后={}）",
                    heightfix$describe(self), heightfix$bogeyStyle(self), leadingBad, trailingBad);
        }
        if (!heightfix$loggedDiagnostic) {
            heightfix$loggedDiagnostic = true;
            HEIGHTFIX_LOG.info("[HeightFix] 判定放宽明细：{}", heightfix$describe(self));
        }
    }

    /**
     * 复算某一端转向架的原生「不兼容」判定（调用 Create / Kuayue 自己的实现，不猜逻辑）。
     */
    @Unique
    private static boolean heightfix$endIncompatible(Carriage carriage, boolean leading) {
        try {
            CarriageBogey bogey = leading ? carriage.leadingBogey() : carriage.trailingBogey();
            if (bogey == null) {
                return false;
            }
            AbstractBogeyBlock<?> type = ((CarriageBogeyAccessor) (Object) bogey).heightfix$getType();
            if (type == null) {
                return false;
            }
            return type.isOnIncompatibleTrack(carriage, leading);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Unique
    private static String heightfix$describe(Carriage carriage) {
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
    private static String heightfix$bogeyStyle(Carriage carriage) {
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
