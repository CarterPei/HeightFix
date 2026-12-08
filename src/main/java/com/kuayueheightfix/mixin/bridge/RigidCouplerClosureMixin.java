package com.kuayueheightfix.mixin.bridge;

import com.kuayueheightfix.compat.ForeignTrackBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 第五处：刚性车厢的车钩闭合容差。
 *
 * <p>{@code RigidCarriageSolver.coupledShape} 的目标函数是
 * {@code |pose.transform(localPivot) - parentPivot| - closure.length}，用<b>三维</b>长度闭合。
 * 判定在字节码偏移 78–106：{@code |error| <= 1e-8 && derivative * branch > 1e-8} 才算成功。</p>
 *
 * <p>跨材质接缝存在 0.375 米高差，两个枢轴分处不同轨面，三维斜距恒大于平面设计长度，
 * 最优残差约 {@code 0.375² / (2 * 车钩长)} ≈ 1.8 cm，永远达不到 1e-8。运动更新随即抛
 * {@code ConstraintFailure: Could not close directed coupler length}，表现为驾驶台推手柄车不动。</p>
 *
 * <p>这里只把<b>第一个</b> {@code 1e-8}（error 接受阈值，ordinal=0）换成配置值，
 * 第二个 {@code 1e-8}（derivative 符号阈值）保持原样，因此仍要求闭合方向正确。
 * 配置为 0 时完全保持原生行为。</p>
 */
@Mixin(targets = "willow.train.hexie.vehicle.kinematics.RigidCarriageSolver", remap = false)
public abstract class RigidCouplerClosureMixin {

    @ModifyConstant(
            method = "coupledShape",
            constant = @org.spongepowered.asm.mixin.injection.Constant(doubleValue = 1.0E-8D, ordinal = 0),
            require = 1,
            remap = false
    )
    private static double heightfix$couplerResidualTolerance(double original) {
        if (!ForeignTrackBridge.enabled()) {
            return original;
        }
        double tolerance = ForeignTrackBridge.couplerResidualTolerance();
        if (tolerance <= 0.0D) {
            return original;
        }
        ForeignTrackBridge.logOnce("coupler-tolerance",
                "[HeightFix/Bridge] 车钩闭合残差容限已放宽到 {} m（原生 1e-8；接缝高差导致约 1.8 cm 残差）",
                String.format("%.4f", tolerance));
        return tolerance;
    }
}
