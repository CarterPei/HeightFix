package com.kuayueheightfix.train;

import com.mojang.logging.LogUtils;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.GlobalRailwayManager;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * 「这次要迁移哪一列车」的判定器。
 *
 * <p>优先级：</p>
 * <ol>
 *   <li><b>玩家正骑乘的车厢</b>：{@code player.getVehicle() instanceof CarriageContraptionEntity}
 *       → {@code entity.getCarriage().train}；</li>
 *   <li><b>半径内最近的列车</b>：遍历 {@code Create.RAILWAYS.sided(level).trains}
 *       （{@code Map<UUID, Train>}），用 {@code Carriage.getPositionInDimension} 过滤维度，
 *       用 {@code TravellingPoint.getPosition(graph)} 取世界坐标算距离。</li>
 * </ol>
 */
public final class TrainLocator {

    private static final Logger LOGGER = LogUtils.getLogger();

    private TrainLocator() {
    }

    /**
     * 找出本次迁移的目标列车。
     *
     * @param level  服务端世界
     * @param player 触发交互的玩家
     * @param radius 第二个策略的搜索半径（格）
     */
    public static Train findCandidate(Level level, Player player, double radius) {
        if (level == null || player == null) {
            return null;
        }

        try {
            if (player.getVehicle() instanceof CarriageContraptionEntity contraption) {
                Carriage carriage = contraption.getCarriage();
                if (carriage != null && carriage.train != null) {
                    return carriage.train;
                }
            }
        } catch (Throwable ignored) {
            // 实体尚未绑定车厢时跳过，继续用半径搜索
        }

        ResourceKey<Level> dimension = level.dimension();
        Vec3 origin = player.position();
        Train best = null;
        double bestDistanceSq = Math.max(0.0D, radius) * Math.max(0.0D, radius);

        try {
            GlobalRailwayManager railways = Create.RAILWAYS.sided(level);
            if (railways == null || railways.trains == null) {
                return null;
            }
            for (Train train : railways.trains.values()) {
                if (train == null || train.graph == null || train.carriages == null || train.carriages.isEmpty()) {
                    continue;
                }
                Carriage head = train.carriages.get(0);
                if (head == null || head.getPositionInDimension(dimension).isEmpty()) {
                    continue;
                }
                TravellingPoint point = head.getLeadingPoint();
                if (point == null) {
                    continue;
                }
                Vec3 position = point.getPosition(train.graph);
                if (position == null) {
                    continue;
                }
                double distanceSq = position.distanceToSqr(origin);
                if (distanceSq <= bestDistanceSq) {
                    bestDistanceSq = distanceSq;
                    best = train;
                }
            }
        } catch (Throwable failed) {
            LOGGER.warn("[KuayueHeightFix] 遍历列车列表失败，本次不迁移。", failed);
            return null;
        }

        return best;
    }
}
