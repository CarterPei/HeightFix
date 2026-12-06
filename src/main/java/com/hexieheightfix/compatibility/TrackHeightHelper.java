package com.hexieheightfix.compatibility;

import com.hexieheightfix.config.TrackHeightConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import com.simibubi.create.content.trains.track.ITrackBlock;

/**
 * 轨道高度补偿计算核心。
 *
 * <p><b>基于真实 Create 6.0.10 API 的核验结论：</b></p>
 * <ul>
 *   <li>轨道中心线高度由接口方法
 *       {@code ITrackBlock#getElevationAtCenter(BlockGetter, BlockPos, BlockState)} 返回，
 *       返回值是 {@code double}，单位是<b>方块</b>（1 方块 = 1 米）。</li>
 *   <li>Hexie 的钢轨顶面实测高度约 0.75 方块（字节码常量 0.7546875），
 *       Kuayue 使用 kasuga_lib 的标准轨道，高度更低（约 0.35 方块），差异约 0.40 方块。</li>
 *   <li>列车的实际运行高度由转向架 {@code AbstractBogeyBlock#getWheelRadius()} 决定，
 *       与轨道中心线高度配合使用。</li>
 * </ul>
 *
 * <p><b>关键结论：</b>轨道高度是一个<b>公开接口的返回值</b>，而非隐藏在私有实现中，
 * 因此<b>首选方案是通过调用 {@code getElevationAtCenter} 读取真实高度并据此对齐</b>，
 * 而非用 Mixin 强行改写内部数值。只有当确认某个模组在 {@code getElevationAtCenter}
 * 之外还有独立的视觉高度实现（例如 Hexie 的 {@code TrackRailSurface}）时，才需要
 * 针对该视觉层做补偿。</p>
 *
 * <p><b>补偿方向约定：</b>以「把 Hexie 轨道降低到 Kuayue 高度」为正方向，
 * Hexie 侧补偿量 = {@code -(hexieHeight - kuayueHeight)}（向下补偿）。
 * 本类只负责计算，不直接修改任何 Create 状态，避免重复补偿。</p>
 */
public final class TrackHeightHelper {

    /** 米 → 方块的换算系数（1 方块 = 1 米）。 */
    public static final double METERS_TO_BLOCKS = 1.0;

    private TrackHeightHelper() {
    }

    /**
     * 读取某位置轨道的真实中心线高度（方块）。
     *
     * <p>直接调用 Create 的公开接口 {@code ITrackBlock#getElevationAtCenter}。</p>
     *
     * @param getter 世界访问器
     * @param pos    轨道方块位置
     * @param state  轨道方块状态
     * @return 轨道中心线高度；若方块不是 ITrackBlock 则返回 NaN 表示不适用
     */
    public static double readTrackElevation(BlockGetter getter, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof ITrackBlock track) {
            return track.getElevationAtCenter(getter, pos, state);
        }
        return Double.NaN;
    }

    /**
     * 返回对某类轨道应施加的高度补偿量（单位：米 / 方块）。
     *
     * <ul>
     *   <li>Hexie 轨道：返回负向补偿 {@code -(hexie - kuayue)}（向下对齐到 Kuayue 高度）；</li>
     *   <li>Kuayue 轨道：返回 0（保持原高度，作为基准）；</li>
     *   <li>其他（含原版 Create）：返回 0。</li>
     * </ul>
     */
    public static double offsetMetersFor(TrackType type) {
        if (type == TrackType.HEXIE) {
            return -TrackHeightConfig.effectiveOffsetMeters();
        }
        return 0.0;
    }

    /**
     * 将米（方块）单位的补偿量转换为 Create 内部单位。
     *
     * <p>经核验，{@code getElevationAtCenter} 直接返回方块单位（double），
     * 因此转换系数为 1.0，方法保留以隔离单位体系，便于未来扩展。</p>
     */
    public static double toInternalUnits(double meters) {
        return meters * METERS_TO_BLOCKS;
    }
}
