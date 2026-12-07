package com.hexieheightfix.train;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class TrainMigrationValidator {

    private static final double STOPPED_EPSILON = 0.01D;

    private TrainMigrationValidator() {
    }

    public static TrainMigrationResult validate(Level level, BlockPos targetPos, TrackGraphLocation target, Train train) {
        if (level == null || targetPos == null) {
            return TrainMigrationResult.fail("缺少有效的世界或目标位置。");
        }
        if (train == null) {
            return TrainMigrationResult.fail("未找到可迁移的列车。");
        }
        if (target == null || target.graph == null) {
            return TrainMigrationResult.fail("目标轨道没有连成铁路网络（或点击位置偏离轨道轴线），无法迁移。");
        }

        if (train.carriages == null || train.carriages.isEmpty()) {
            return TrainMigrationResult.fail("列车没有车厢，无法迁移。");
        }
        for (Carriage carriage : train.carriages) {
            if (carriage == null || carriage.getLeadingPoint() == null || carriage.getTrailingPoint() == null) {
                return TrainMigrationResult.fail("列车车厢的行进点不完整，无法安全迁移。");
            }
        }

        if (train.derailed) {
            return TrainMigrationResult.fail("列车处于脱轨状态，无法迁移。");
        }
        if (Math.abs(train.speed) > STOPPED_EPSILON) {
            return TrainMigrationResult.fail(String.format(
                    "列车尚未停稳（当前速度 %.3f），请先停车再迁移。", train.speed));
        }

        TrackGraph source = TrackGraphLocator.graphOf(train);
        if (source == null) {
            return TrainMigrationResult.fail("无法识别列车当前所属的铁路网络。");
        }
        if (source == target.graph) {
            return TrainMigrationResult.fail("列车已经在这条铁路网络上；同一网络内微调位置请用原版流程"
                    + "（先右键车厢，再右键目标轨道）。");
        }

        return TrainMigrationResult.ok("校验通过，可执行迁移。");
    }
}
