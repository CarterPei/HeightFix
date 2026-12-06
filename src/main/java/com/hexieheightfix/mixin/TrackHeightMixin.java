package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.HeightCompensation;
import com.simibubi.create.content.trains.track.TrackMaterial;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hexie 轨道钢轨表面高度补偿 Mixin（v0.2 注入点修正版）。
 *
 * <p><b>为什么不再注入 {@code TrackRailSurface}（重要，勿回退）：</b></p>
 * <p>对 Hexie 1.0.0-hoshino-alpha 的 {@code TrackRailSurface} 做 {@code javap -p -c} 逐指令核对后确认：</p>
 * <pre>
 * private final double surfaceHeight;
 *   &lt;init&gt;: putfield surfaceHeight         // 构造期写入
 *   &lt;init&gt;: getfield surfaceHeight x2      // 仅用于 endpoint(...) 建 start/end
 *   sectionAt(...): getfield surfaceHeight   // private，仅构造期调用
 *   residual(...):  getfield surfaceHeight   // private，仅构造期调用
 * public contact(double): 只读 sections[]    // 构造期已烘焙
 * </pre>
 * <p>即：构造器 RETURN 之后 {@code surfaceHeight} 字段<b>再无任何读取点</b>
 * （{@code contact()} 读的是构造期烘焙好的 {@code sections} 数组）。
 * 因此「在 {@code <init>} RETURN 处扣减该字段」是<b>空操作</b>，不改变任何几何。</p>
 *
 * <p><b>真正的高度来源是唯一漏斗方法：</b></p>
 * <pre>
 * CreateRailwayBackend.surfaceHeight(TrackMaterial) : D   // public static synchronized
 *   DEFINITIONS.get(material) → RailwayDefinition.railSurfaceHeight()
 *   缺省返回 0.75d
 * </pre>
 * <p>该方法被 {@code TrackRailSurface} 构造器、{@code TrackRailSurface.endpoint(...)}
 * 以及 {@code CreateRailwayBackend.heightIncrease(...)} 共同调用，因此在此统一扣减可一次性覆盖：
 * 钢轨几何、端点截面、碰撞箱、渲染参数与<b>列车抬升量</b>。</p>
 *
 * <p><b>连带效果（设计意图）：</b>{@code heightIncrease = 0.4074 + surfaceHeight - 0.75}，
 * 当 surfaceHeight 由 0.75 降到 0.35 时，抬升量自动变为 {@code 0.0074}（≈0），
 * 即 Hexie 轨道整体高度与 Kuayue / Create 对齐。</p>
 *
 * <p><b>安全边界：</b>本类只含一个静态注入处理器，不定义任何字段或辅助方法，
 * 避免向 Hexie 的目标类合并成员；配置未就绪时由
 * {@link HeightCompensation#offsetMeters()} 返回 0 并自动重试，绝不抛异常打断 Hexie 逻辑。</p>
 */
@Mixin(targets = "willow.train.hexie.compat.create.track.CreateRailwayBackend", remap = false)
public abstract class TrackHeightMixin {

    /**
     * 在 {@code CreateRailwayBackend.surfaceHeight(TrackMaterial)} 返回前扣减高度差。
     *
     * @param material 轨道材质（Hexie 为每种铁路定义注册）
     * @param cir      返回值回调，可改写返回值
     */
    @Inject(
            method = "surfaceHeight(Lcom/simibubi/create/content/trains/track/TrackMaterial;)D",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private static void heightfix$compensateSurfaceHeight(TrackMaterial material,
                                                          CallbackInfoReturnable<Double> cir) {
        // 只处理 Hexie 自己注册的轨道材质：Create / Kuayue 材质也会走同一个缺省分支（0.75），
        // 若不筛选，会把 Create 原生轨道的 heightIncrease 一并改掉（副作用）。
        if (material == null || material.trackType == null || material.trackType.id == null
                || !"hexie".equals(material.trackType.id.getNamespace())) {
            return;
        }
        double offset = HeightCompensation.offsetMeters();
        if (offset == 0.0D) {
            return;
        }
        double original = cir.getReturnValue();
        double adjusted = Math.max(0.0D, original - offset);
        cir.setReturnValue(adjusted);
        HeightCompensation.logAppliedOnce(material.id, original, adjusted, offset);
    }
}
