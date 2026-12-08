package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.ForeignTrackBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import willow.train.hexie.bridge.railway.TrackGeometryView;
import willow.train.hexie.railway.graph.TrackRoute;

/**
 * 第四处：跨材质接缝的连续性判定。
 *
 * <p>{@code TrackRoute.measure} 对每一段取「上一段末端采样点」与「本段起点采样点」，
 * 用三维距离比较，超过 {@code 1.0E-4} 即抛 {@code IllegalArgumentException: Disconnected route at
 * segment N}。Hexie 轨面为 0.75，目标轨道按 {@code kuayueRailHeight} 铺到 0.375，接缝处天然相差
 * 0.375，于是跨材质路线一扩展就崩在服务器 tick 线程。</p>
 *
 * <p>这里只重定向 {@code measure} 内部对 {@code distance} 的调用，改为水平（x/z）距离：
 * 水平真断裂仍然大于容差并照旧抛错，垂直台阶被容忍并留一行日志。
 * 段长累加（{@code ArcMap.length()}）不走这个调用，因此不影响里程与定位。</p>
 */
@Mixin(TrackRoute.class)
public abstract class TrackRouteContinuityMixin {

    @Redirect(
            method = "measure",
            at = @At(
                    value = "INVOKE",
                    target = "Lwillow/train/hexie/railway/graph/TrackRoute;distance(Lwillow/train/hexie/bridge/railway/TrackGeometryView$Vector;Lwillow/train/hexie/bridge/railway/TrackGeometryView$Vector;)D"
            ),
            require = 1,
            remap = false
    )
    private static double heightfix$continuityDistance(TrackGeometryView.Vector from,
                                                      TrackGeometryView.Vector to) {
        double dx = from.x() - to.x();
        double dy = from.y() - to.y();
        double dz = from.z() - to.z();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        if (!ForeignTrackBridge.enabled() || !ForeignTrackBridge.relaxesSeamContinuity()) {
            return Math.sqrt(horizontal * horizontal + dy * dy);
        }

        double gap = Math.abs(dy);
        if (gap > 1.0E-4D && horizontal <= 1.0E-4D) {
            ForeignTrackBridge.noteSeamGap(gap, horizontal);
        }
        return horizontal;
    }
}
