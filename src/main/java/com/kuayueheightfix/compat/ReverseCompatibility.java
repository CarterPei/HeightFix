package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.kuayueheightfix.mixin.CarriageBogeyAccessor;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import net.minecraft.resources.ResourceLocation;

/**
 * 反向兼容的统一判据。混入层只负责取原生返回值，判定本身集中在这里。
 *
 * <p>原则：{@code UNKNOWN} 永远不等于「可放行」。只有「原生确实判为不兼容」且
 * 「该端确实压在目标轨道上」时才放宽。</p>
 */
public final class ReverseCompatibility {

    public enum Decision {
        /** 可以放宽为兼容。 */
        RELAX,
        /** 保持 Create 原生结果。 */
        KEEP_NATIVE,
        /** 状态无法确定，保持原生结果并允许输出诊断。 */
        UNKNOWN
    }

    private ReverseCompatibility() {
    }

    public static Decision decide(Carriage carriage) {
        if (carriage == null) {
            return Decision.UNKNOWN;
        }
        String target = KuayueHeightConfig.trackNamespace();
        boolean anyIncompatibleOnTarget = false;
        for (boolean leading : new boolean[]{true, false}) {
            Boolean nativeIncompatible = nativeIncompatible(carriage, leading);
            if (nativeIncompatible == null) {
                return Decision.UNKNOWN;
            }
            if (!nativeIncompatible) {
                continue;
            }
            ResourceLocation typeId = TrackSampler.typeId(carriage, leading);
            if (typeId == null) {
                return Decision.UNKNOWN;
            }
            if (!TrackSampler.onTarget(carriage, leading, target)) {
                return Decision.KEEP_NATIVE;
            }
            anyIncompatibleOnTarget = true;
        }
        return anyIncompatibleOnTarget ? Decision.RELAX : Decision.KEEP_NATIVE;
    }

    /**
     * 复算某一端转向架的原生「不兼容」判定。
     *
     * <p>调用的是 {@code AbstractBogeyBlock.isOnIncompatibleTrack(Carriage, boolean)}，
     * 其字节码只读取 {@code TravellingPoint.edge} 并比较 TrackType 引用，不会回环到
     * {@code Carriage.isOnIncompatibleTrack()}，因此不存在递归。</p>
     *
     * @return {@code null} 表示无法判定（转向架为空、accessor 未应用、调用抛异常）
     */
    public static Boolean nativeIncompatible(Carriage carriage, boolean leading) {
        CarriageBogey bogey = leading ? carriage.leadingBogey() : carriage.trailingBogey();
        if (bogey == null) {
            return null;
        }
        if (!(bogey instanceof CarriageBogeyAccessor accessor)) {
            return null;
        }
        AbstractBogeyBlock<?> type = accessor.heightfix$getType();
        if (type == null) {
            return null;
        }
        try {
            return type.isOnIncompatibleTrack(carriage, leading);
        } catch (IllegalStateException notReady) {
            return null;
        }
    }

    /** 该端转向架是否属于 Hexie。 */
    public static boolean isHexieBogey(Carriage carriage, boolean leading) {
        CarriageBogey bogey = leading ? carriage.leadingBogey() : carriage.trailingBogey();
        return bogey != null && KuayueTrackTypes.isHexieStyle(bogey.getStyle());
    }
}
