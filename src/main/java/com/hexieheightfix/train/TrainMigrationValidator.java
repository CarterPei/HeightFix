package com.hexieheightfix.train;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 列车迁移前置校验器（只判断、不改动任何数据）。
 *
 * <p>与 {@link TrainMigrationHandler} 共同构成「先校验、后执行」的事务式流程：
 * 本类全部校验通过后才调用 Create 原生迁移；任何一项失败都返回原因，
 * 列车与轨道图保持原样。</p>
 *
 * <p><b>校验项与依据（Create 6.0.10，全部为公开成员）：</b></p>
 * <ul>
 *   <li>{@code Train.carriages}（{@code List<Carriage>}）——列车必须有车厢；</li>
 *   <li>{@code Carriage.getLeadingPoint() / getTrailingPoint()}——每节车厢的行进点必须完整；</li>
 *   <li>{@code Train.derailed}——脱轨状态不迁移；</li>
 *   <li>{@code Train.speed}——必须停稳（按 {@code 0.01} 容差判断），
 *       避免「列车正在跑动时被整体瞬移到别的网络」这种半途状态；</li>
 *   <li>{@code Train.graph} 与目标 {@code TrackGraphLocation.graph}——必须是<b>两个不同的</b>网络。
 *       同一网络内的位置微调属于 Create 原版扳手流程的职责，本模组不接管。</li>
 * </ul>
 */
public final class TrainMigrationValidator {

    /** 判定「已停稳」的速度容差（格/刻）。Create 停车后 {@code Train.speed} 精确归零。 */
    private static final double STOPPED_EPSILON = 0.01D;

    private TrainMigrationValidator() {
    }

    /**
     * 执行完整校验。
     *
     * @param level      服务端世界
     * @param targetPos  目标轨道方块位置
     * @param target     已解析出的目标轨道位置信息（可为 {@code null}，此时判为失败）
     * @param train      待迁移的列车（可为 {@code null}，此时判为失败）
     */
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

        // 1. 列车结构完整
        if (train.carriages == null || train.carriages.isEmpty()) {
            return TrainMigrationResult.fail("列车没有车厢，无法迁移。");
        }
        for (Carriage carriage : train.carriages) {
            if (carriage == null || carriage.getLeadingPoint() == null || carriage.getTrailingPoint() == null) {
                return TrainMigrationResult.fail("列车车厢的行进点不完整，无法安全迁移。");
            }
        }

        // 2. 列车状态
        if (train.derailed) {
            return TrainMigrationResult.fail("列车处于脱轨状态，无法迁移。");
        }
        if (Math.abs(train.speed) > STOPPED_EPSILON) {
            return TrainMigrationResult.fail(String.format(
                    "列车尚未停稳（当前速度 %.3f），请先停车再迁移。", train.speed));
        }

        // 3. 源网络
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
