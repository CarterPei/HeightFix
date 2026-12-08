package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.RouteDiag;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.station.GlobalStation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;

/**
 * 时刻表 / 自动驾驶诊断：只读，不改判定结果。
 *
 * <p>Create 的路线分两步：{@code search} 在图上做 A* 并回调候选站，
 * {@code findPathTo} 把结果整理成 {@code DiscoveredPath}，{@code startNavigation} 接管。
 * 注意 {@code search} 本身不写 {@code currentPath}，所以只能从 {@code findPathTo} 的返回值判断成败。</p>
 */
@Mixin(value = Navigation.class, remap = false)
public abstract class NavigationRouteDiagMixin {

    @Shadow
    public Train train;

    @Inject(
            method = "findPathTo(Ljava/util/ArrayList;D)"
                    + "Lcom/simibubi/create/content/trains/graph/DiscoveredPath;",
            at = @At("RETURN"),
            remap = false
    )
    private void heightfix$logPathList(ArrayList<GlobalStation> stations, double maxDistance,
                                       CallbackInfoReturnable<DiscoveredPath> cir) {
        RouteDiag.pathList(train, stations == null ? 0 : stations.size(), cir.getReturnValue());
    }

    @Inject(
            method = "findPathTo(Lcom/simibubi/create/content/trains/station/GlobalStation;D)"
                    + "Lcom/simibubi/create/content/trains/graph/DiscoveredPath;",
            at = @At("RETURN"),
            remap = false
    )
    private void heightfix$logPath(GlobalStation target, double maxDistance,
                                   CallbackInfoReturnable<DiscoveredPath> cir) {
        RouteDiag.pathResult(train, target, cir.getReturnValue());
    }

    @Inject(
            method = "startNavigation(Lcom/simibubi/create/content/trains/graph/DiscoveredPath;)D",
            at = @At("RETURN"),
            remap = false
    )
    private void heightfix$logStart(DiscoveredPath path, CallbackInfoReturnable<Double> cir) {
        Double value = cir.getReturnValue();
        RouteDiag.started(train, path, value == null ? Double.NaN : value);
    }
}
