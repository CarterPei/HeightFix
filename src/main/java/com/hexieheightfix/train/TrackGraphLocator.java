package com.hexieheightfix.train;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import net.createmod.catnip.data.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class TrackGraphLocator {

    private TrackGraphLocator() {
    }

    public static TrackGraph graphOf(Train train) {
        return train == null ? null : train.graph;
    }

    public static boolean isTrack(BlockState state) {
        return state != null && state.getBlock() instanceof ITrackBlock;
    }

    public static TrackGraphLocation locateAt(Level level, BlockPos pos, BlockState state, Vec3 hitLocation) {
        if (level == null || pos == null || !isTrack(state) || hitLocation == null) {
            return null;
        }
        try {
            ITrackBlock track = (ITrackBlock) state.getBlock();
            Pair<Vec3, Direction.AxisDirection> nearest = track.getNearestTrackAxis(level, pos, state, hitLocation);
            if (nearest == null) {
                return null;
            }
            Vec3 axisPoint = nearest.getFirst();
            Direction.AxisDirection axisDirection = nearest.getSecond();
            if (axisPoint == null || axisDirection == null) {
                return null;
            }

            return com.simibubi.create.content.trains.graph.TrackGraphHelper
                    .getGraphLocationAt(level, pos, axisDirection, axisPoint);
        } catch (Throwable failed) {
            return null;
        }
    }

    public static TrackGraphLocation locateAt(Level level, BlockPos pos) {
        if (pos == null) {
            return null;
        }
        return locateAt(level, pos, level.getBlockState(pos), Vec3.atCenterOf(pos));
    }
}
