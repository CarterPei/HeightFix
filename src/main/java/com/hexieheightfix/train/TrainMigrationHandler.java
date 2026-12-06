package com.hexieheightfix.train;

import com.hexieheightfix.compatibility.TrackCompatibilityHelper;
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
 * <p><b>核心结论（javap 核实，并非重写）：Create 6.0.10 自带完整的跨网络迁移能力</b>，
 * 就是 {@code TrainRelocator.relocate(Train, Level, BlockPos, BezierTrackPointLocation,
 * boolean, Vec3, boolean)}。它的字节码可分成严格的两段：</p>
 *
 * <pre>
 * 偏移 34 ~ 97   解析目标轨道位置（TrackGraphHelper.getGraphLocationAt）
 * 偏移 175~239   从目标点构造 TravellingPoint，反向铺设整列车 → 校验阶段（只读）
 * 偏移 374 ~ 518 逐段检查：越过轨道尽头 / 与其他列车冲突 → 返回 false（只读）
 * 偏移 526 ~ 658 真正改动：leaveStation、derailed=false、graph=目标图、speed=0、
 *                migratingPoints 清空、cancelStall、必要时 cancelNavigation、
 *                逐点重设 node1/node2/edge/position、updateContraptionAnchors、
 *                status.successfulMigration()、collectInitiallyOccupiedSignalBlocks()
 * </pre>
 *
 * <p>因此它天然满足两条硬性要求：</p>
 * <ul>
 *   <li><b>严禁解散重组</b>：全程不碰 {@code Train.carriages}，不生成新列车，只改行进点；</li>
 *   <li><b>事务性</b>：所有改动都排在「铺设校验」之后，校验不过就 {@code return false}，
 *       列车与轨道图不会有任何变化。</li>
 * </ul>
 *
 * <p>本类额外做三件事：目标方块必须是 Hexie 轨道、迁移前先跑
 * {@link TrainMigrationValidator}、迁移后用「{@code Train.graph} 是否已经等于目标图」
 * 作为成功判据（而不是只信返回值），失败时明确告知「列车状态未改变」。</p>
 */
public final class TrainMigrationHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private TrainMigrationHandler() {
    }

    /**
     * 把列车迁移到 {@code targetPos} 所在的铁路网络。
     *
     * @param level       服务端世界
     * @param targetPos   玩家右键命中的轨道方块
     * @param hitLocation 命中点的世界坐标（用于判定轨道轴线方向，不能用方块中心代替）
     * @param player      执行迁移的玩家（仅用于日志）
     * @param train       待迁移的列车
     */
    public static TrainMigrationResult migrate(Level level, BlockPos targetPos, Vec3 hitLocation,
                                               Player player, Train train) {
        if (level == null || level.isClientSide() || targetPos == null) {
            return TrainMigrationResult.fail("迁移只能在服务端执行。");
        }

        BlockState targetState = level.getBlockState(targetPos);
        if (!TrackCompatibilityHelper.isHexie(targetState)) {
            return TrainMigrationResult.fail("目标方块不是 Hexie 轨道。");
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
            // direction 仅在 bezier != null 时被读取，直道传 true 即可；
            // 最后一个 false = 不进入客户端可视化分支，直接走服务端改动路径。
            returned = TrainRelocator.relocate(train, level, targetPos, null, true, hitLocation, false);
        } catch (Throwable failed) {
            LOGGER.error("[HeightFix] 调用 Create 原生迁移时抛出异常，列车「{}」未迁移。", trainName, failed);
            return TrainMigrationResult.fail("迁移过程发生异常，列车状态未改变：" + failed.getClass().getSimpleName());
        }

        // 成功判据：Train.graph 已被改写成目标图（字节码中这一改写只在全文校验通过后执行）。
        boolean switched = train.graph != null && train.graph == target.graph;
        if (!switched) {
            LOGGER.info("[HeightFix] 迁移未执行：列车「{}」，relocate 返回 {}，graph 仍为原值。",
                    trainName, returned);
            return TrainMigrationResult.fail("目标位置放不下整列车（空间不足或与其他列车冲突），"
                    + "迁移未执行，列车状态保持不变。");
        }

        LOGGER.info("[HeightFix] 列车「{}」已迁移：{} → {}（目标方块 {}，操作者 {}，relocate 返回 {}）。",
                trainName,
                describe(sourceGraph), describe(target.graph),
                targetPos.toShortString(),
                player == null ? "未知" : player.getName().getString(),
                returned);
        return TrainMigrationResult.ok("列车「" + trainName + "」已迁移到该 Hexie 铁路网络。");
    }

    /** 网络标识：用 UUID 前 8 位，避免日志太长。 */
    private static String describe(TrackGraph graph) {
        if (graph == null || graph.id == null) {
            return "unknown";
        }
        String id = graph.id.toString();
        return "graph#" + id.substring(0, Math.min(8, id.length()));
    }
}
