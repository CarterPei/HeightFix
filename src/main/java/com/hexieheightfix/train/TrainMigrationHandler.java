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

public final class TrainMigrationHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private TrainMigrationHandler() {
    }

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

            returned = TrainRelocator.relocate(train, level, targetPos, null, true, hitLocation, false);
        } catch (Throwable failed) {
            LOGGER.error("[HeightFix] 调用 Create 原生迁移时抛出异常，列车「{}」未迁移。", trainName, failed);
            return TrainMigrationResult.fail("迁移过程发生异常，列车状态未改变：" + failed.getClass().getSimpleName());
        }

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

    private static String describe(TrackGraph graph) {
        if (graph == null || graph.id == null) {
            return "unknown";
        }
        String id = graph.id.toString();
        return "graph#" + id.substring(0, Math.min(8, id.length()));
    }
}
