package com.hexieheightfix.train;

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

public final class TrainLocator {

    private static final Logger LOGGER = LogUtils.getLogger();

    private TrainLocator() {
    }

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
            LOGGER.warn("[HeightFix] 遍历列车列表失败，本次不迁移。", failed);
            return null;
        }

        return best;
    }
}
