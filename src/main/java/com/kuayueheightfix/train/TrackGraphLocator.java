package com.kuayueheightfix.train;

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

/**
 * 「方块位置 → 铁路网络（{@code TrackGraph}）」解析器。
 *
 * <p>全部基于 Create 6.0.10 的真实公共 API（已 javap 核实）：</p>
 * <ol>
 *   <li>{@code ITrackBlock.getNearestTrackAxis(BlockGetter, BlockPos, BlockState, Vec3)}
 *       → {@code Pair<Vec3, Direction.AxisDirection>}：点击点最近的那条轨道轴线；</li>
 *   <li>{@code TrackGraphHelper.getGraphLocationAt(Level, BlockPos, AxisDirection, Vec3)}
 *       → {@code TrackGraphLocation}：由 Create 自己完成「节点位置 → 所属图 → 定位节点 →
 *       逐条连接比对方向」，命中返回带 {@code graph} 的结果，未命中返回 {@code null}。</li>
 * </ol>
 *
 * <p>第 2 步正是 {@code TrainRelocator.relocate} 内部对直道使用的同一套调用
 * （字节码偏移 34~97），所以本模组的解析结果与 Create 原生扳手迁移完全一致。</p>
 *
 * <p><b>弯道（Bezier）不处理</b>：弯道需要客户端 {@code TrackBlockOutline.result} 提供的
 * {@code BezierTrackPointLocation}，服务端拿不到。弯道请用 Create 原生两步式流程。</p>
 */
public final class TrackGraphLocator {

    private TrackGraphLocator() {
    }

    /** 读取列车当前所属的铁路网络（Create 公开字段 {@code Train.graph}）。 */
    public static TrackGraph graphOf(Train train) {
        return train == null ? null : train.graph;
    }

    /** 方块状态是否为 Create 体系轨道（实现 {@code ITrackBlock}）。 */
    public static boolean isTrack(BlockState state) {
        return state != null && state.getBlock() instanceof ITrackBlock;
    }

    /**
     * 解析某个轨道方块在 {@code hitLocation} 处所属的铁路网络。
     *
     * @param hitLocation 玩家点击命中的世界坐标（{@code BlockHitResult.getLocation()}）
     * @return 目标轨道位置信息；轨道未成网或点击方向对不上时返回 {@code null}
     */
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
            // 全限定名调用：避免与同名工具类混淆
            return com.simibubi.create.content.trains.graph.TrackGraphHelper
                    .getGraphLocationAt(level, pos, axisDirection, axisPoint);
        } catch (Throwable failed) {
            return null;
        }
    }

    /** 便捷重载：没有真实点击坐标时用方块中心近似（仅诊断用）。 */
    public static TrackGraphLocation locateAt(Level level, BlockPos pos) {
        if (pos == null) {
            return null;
        }
        return locateAt(level, pos, level.getBlockState(pos), Vec3.atCenterOf(pos));
    }
}
