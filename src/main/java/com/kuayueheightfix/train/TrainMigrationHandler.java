package com.kuayueheightfix.train;

import com.kuayueheightfix.compat.KuayueTrackTypes;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TrainRelocator;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * 列车跨网络迁移执行器（Create 扳手迁移的封装）。
 *
 * <p><b>Create 6.0.10 自带完整的跨网络迁移能力</b>，就是
 * {@code TrainRelocator.relocate(Train, Level, BlockPos, BezierTrackPointLocation,
 * boolean, Vec3, boolean)}。它的字节码严格分成两段：</p>
 *
 * <pre>
 * 偏移 34 ~ 239   解析目标位置并反向铺设整列车（只读）
 * 偏移 374 ~ 518  逐段检查轨道尽头 / 与其他列车冲突（只读）
 * 偏移 526 ~ 658  真正改动：graph=目标图、speed=0、逐点重设 node/edge/position、
 *                 updateContraptionAnchors、status.successfulMigration()
 * </pre>
 *
 * <p>所以它天然满足两条硬性要求：<b>严禁解散重组</b>（全程不碰 {@code Train.carriages}）、
 * <b>事务性</b>（校验不过就 {@code return false}，列车与轨道图完全不变）。</p>
 *
 * <p>本类在其之上加三件事：目标方块必须属于 Kuayue 轨道、迁移前跑
 * {@link TrainMigrationValidator}、迁移后用「{@code Train.graph} 是否已等于目标图」
 * 作为成功判据（而不是只信返回值）。</p>
 */
public final class TrainMigrationHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private TrainMigrationHandler() {
    }

    /**
     * 把列车迁移到 {@code targetPos} 所在的铁路网络。
     *
     * @param hitLocation 命中点的世界坐标（用于判定轨道轴线方向，不能用方块中心代替）
     */
    public static TrainMigrationResult migrate(Level level, BlockPos targetPos, Vec3 hitLocation,
                                               Player player, Train train) {
        if (level == null || level.isClientSide() || targetPos == null) {
            return TrainMigrationResult.fail("迁移只能在服务端执行。");
        }

        BlockState targetState = level.getBlockState(targetPos);
        if (!KuayueTrackTypes.isTargetTrack(targetState)) {
            return TrainMigrationResult.fail("目标方块不是 Kuayue 轨道。");
        }

        TrackGraphLocation target = TrackGraphLocator.locateAt(level, targetPos, targetState, hitLocation);
        TrainMigrationResult check = TrainMigrationValidator.validate(level, targetPos, target, train);
        if (!check.success()) {
            return check;
        }

        String trainName = train.name == null ? "（未命名）" : train.name.getString();
        TrackGraph sourceGraph = TrackGraphLocator.graphOf(train);

        boolean returned;
        try {
            // bezier 传 null（弯道需要客户端信息，本入口只处理直道）；
            // direction 仅在 bezier != null 时被读取；
            // 最后一个 false = 不进入客户端可视化分支，直接走服务端改动路径。
            returned = TrainRelocator.relocate(train, level, targetPos, null, true, hitLocation, false);
        } catch (Throwable failed) {
            LOGGER.error("[KuayueHeightFix] 调用 Create 原生迁移时抛出异常，列车「{}」未迁移。", trainName, failed);
            return TrainMigrationResult.fail("迁移过程发生异常，列车状态未改变：" + failed.getClass().getSimpleName());
        }

        // 成功判据：Train.graph 已被改写成目标图（该改写只在全文校验通过后执行）
        boolean switched = train.graph != null && train.graph == target.graph;
        if (!switched) {
            LOGGER.info("[KuayueHeightFix] 迁移未执行：列车「{}」，relocate 返回 {}，graph 仍为原值。",
                    trainName, returned);
            return TrainMigrationResult.fail("目标位置放不下整列车（空间不足或与其他列车冲突），"
                    + "迁移未执行，列车状态保持不变。");
        }

        LOGGER.info("[KuayueHeightFix] 列车「{}」已迁移：{} → {}（目标方块 {}，操作者 {}，relocate 返回 {}）。",
                trainName,
                describe(sourceGraph), describe(target.graph),
                targetPos.toShortString(),
                player == null ? "未知" : player.getName().getString(),
                returned);
        return TrainMigrationResult.ok("列车「" + trainName + "」已迁移到该 Kuayue 铁路网络。");
    }

    /** 网络标识：取 UUID 前 8 位。 */
    private static String describe(TrackGraph graph) {
        if (graph == null || graph.id == null) {
            return "unknown";
        }
        String id = graph.id.toString();
        return "graph#" + id.substring(0, Math.min(8, id.length()));
    }
}
