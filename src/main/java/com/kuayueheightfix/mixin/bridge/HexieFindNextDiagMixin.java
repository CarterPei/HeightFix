package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.station.GlobalStation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;

/**
 * {@code findNext} 的只读探针：把「为什么预览是 null」钉到具体数值上。
 *
 * <p>字节码事实（{@code CreateWaypointSupport.findNext}）：</p>
 *
 * <pre>
 * 候选 = 名字 matches 正则的站台；候选为空 → null
 * path = new PreviewNavigation(train, 原点, null, 方向).findPathTo(候选, MAX)
 * if (path == null || !isFinite(path.distance) || path.distance == 0) → null
 * if (Math.signum(path.distance) != 方向) → null      ← 站台在车后方就一律放弃
 * </pre>
 *
 * <p>所以 null 有四个来源，这里把前两个（候选数、规划结果）与入口参数（方向、端点、
 * 速度、{@code currentlyBackwards}）全部打出来，一次跑就能定位。</p>
 *
 * <p>注意：{@code findNext} 返回 {@code PreviewNavigation} 而非 void，因此即使注入点是
 * {@code HEAD}，回调也必须是 {@code CallbackInfoReturnable} —— Mixin 按目标返回类型判定，
 * 与注入点位置无关。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.signal.CreateWaypointSupport", remap = false)
public abstract class HexieFindNextDiagMixin {

    private static final String FIND_NEXT = "findNext(Lcom/simibubi/create/content/trains/entity/Train;"
            + "Lcom/simibubi/create/content/trains/graph/TrackGraph;"
            + "Lcom/simibubi/create/content/trains/entity/TravellingPoint;"
            + "Lcom/simibubi/create/content/trains/station/GlobalStation;I"
            + "Lcom/simibubi/create/content/trains/schedule/destination/DestinationInstruction;)"
            + "Lwillow/train/hexie/compat/create/signal/CreateWaypointSupport$PreviewNavigation;";

    @Inject(method = FIND_NEXT, at = @At("HEAD"), remap = false)
    private static void heightfix$findNextEnter(Train train, TrackGraph graph, TravellingPoint origin,
                                               GlobalStation station, int direction,
                                               DestinationInstruction instruction, CallbackInfoReturnable<Object> cir) {
        RouteDiag.findNextEnter(train, direction, origin, instruction);
    }

    /**
     * 只记录，不改变返回：{@code findPathTo} 的结果决定后面所有分支。
     */
    @Redirect(
            method = FIND_NEXT,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/simibubi/create/content/trains/entity/Navigation;"
                            + "findPathTo(Ljava/util/ArrayList;D)"
                            + "Lcom/simibubi/create/content/trains/graph/DiscoveredPath;"
            ),
            remap = false
    )
    private static DiscoveredPath heightfix$logFindPathTo(Navigation navigation,
                                                          ArrayList<GlobalStation> stations,
                                                          double maxDistance) {
        DiscoveredPath path = navigation.findPathTo(stations, maxDistance);
        Object train = navigation == null ? null : navigation.train;
        RouteDiag.findNextPath(train instanceof Train t ? t : null,
                stations == null ? 0 : stations.size(), path);
        return path;
    }
}
