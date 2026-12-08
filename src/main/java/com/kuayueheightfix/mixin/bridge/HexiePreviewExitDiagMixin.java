package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.RouteDiag;
import com.simibubi.create.content.trains.entity.Train;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code buildPreview} 的逐出口探针（只读）。
 *
 * <p>{@code buildPreview} 有 5 个出口，前 4 个都可能返回 null，而 Hexie 全部静默。
 * 用 {@code @At(value = "RETURN", ordinal = n)} 钉住每一个出口，就能一次定位是哪一个提前退出：</p>
 *
 * <table>
 *   <tr><th>ordinal</th><th>字节码偏移</th><th>条件</th></tr>
 *   <tr><td>0</td><td>14</td><td>{@code !currentInstruction(train) || train.graph == null}</td></tr>
 *   <tr><td>1</td><td>136</td><td>当前 TravellingPoint 没有 edge</td></tr>
 *   <tr><td>2</td><td>233</td><td>当前时刻表条目不是 DestinationInstruction</td></tr>
 *   <tr><td>3</td><td>253</td><td>{@code findNext(...) == null}</td></tr>
 *   <tr><td>4</td><td>—</td><td>成功（返回 Preview）</td></tr>
 * </table>
 */
@Mixin(targets = "willow.train.hexie.compat.create.signal.CreateWaypointSupport", remap = false)
public abstract class HexiePreviewExitDiagMixin {

    private static final String METHOD = "buildPreview(Lcom/simibubi/create/content/trains/entity/Train;)"
            + "Lwillow/train/hexie/compat/create/signal/CreateWaypointSupport$Preview;";

    @Inject(method = METHOD, at = @At(value = "RETURN", ordinal = 0), remap = false)
    private static void heightfix$exit0(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewExit(train, 0, "无当前指令 或 train.graph 为 null");
    }

    @Inject(method = METHOD, at = @At(value = "RETURN", ordinal = 1), remap = false)
    private static void heightfix$exit1(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewExit(train, 1, "当前 TravellingPoint 没有 edge");
    }

    @Inject(method = METHOD, at = @At(value = "RETURN", ordinal = 2), remap = false)
    private static void heightfix$exit2(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewExit(train, 2, "时刻表当前条目不是 DestinationInstruction");
    }

    @Inject(method = METHOD, at = @At(value = "RETURN", ordinal = 3), remap = false)
    private static void heightfix$exit3(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewExit(train, 3, "findNext 返回 null（无匹配站台 / 无路线 / 距离符号与行车方向不符）");
    }

    @Inject(method = METHOD, at = @At(value = "RETURN", ordinal = 4), remap = false)
    private static void heightfix$exit4(Train train, CallbackInfoReturnable<Object> cir) {
        RouteDiag.previewExit(train, 4, "成功");
    }
}
