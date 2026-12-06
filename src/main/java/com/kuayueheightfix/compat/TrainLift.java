package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 列车实体高度修正解析器（Hexie 列车 → Kuayue 轨道）。
 *
 * <h2>为什么需要压低（几何推导，已在另一方向被实测证实）</h2>
 * <ul>
 *   <li>Hexie 钢轨顶面在方块内 <b>0.75</b>，Kuayue 为 <b>0.375</b>（实机测量）；</li>
 *   <li>Create 的列车位置<b>只由轨道曲线决定</b>，与轨道模型高度无关
 *       （{@code TravellingPoint#getPosition}，不含 {@code TrackMaterial} 的任何高度）；</li>
 *   <li>反方向的实测结论：<b>Kuayue 列车在 Hexie 轨道上会陷进钢轨 0.375</b>
 *       —— 这说明两套轨道的曲线上表面处于同一基准，只有模型高度不同，
 *       而 Kuayue 列车的轮底正好对齐 0.375 的钢轨。</li>
 * </ul>
 * <p>由此可推：为 0.75 钢轨设计的 Hexie 列车，其轮底比 Kuayue 钢轨高
 * {@code 0.75 - 0.375 = 0.375}，跑在 Kuayue 轨道上会<b>悬空 0.375 格</b>，
 * 因此本模组把它<b>压低</b>同样的量。</p>
 *
 * <p><b>注意</b>：这一条是几何推导，不是本方向上的实机测量。Hexie 的车体定位走它自己的
 * {@code SnapshotBodyAnchor} 体系，压低量与线上的真实观感可能略有出入，
 * 因此把 {@code entityLiftMeters} 与 {@code extraLiftPixels} 做成配置，
 * 另外提供了 {@code extraLiftPixels} 的像素级微调。首次实机务必确认方向与力度。</p>
 *
 * <p><b>判别方式</b>：只压低「位于 Kuayue 轨道上」且「转向架是 Hexie 自家」的车厢 ——
 * Kuayue / Create 自家转向架本来就与 Kuayue 钢轨对齐，压低会让它们陷进钢轨。</p>
 */
public final class TrainLift {

    private static final Logger LOGGER = LoggerFactory.getLogger("KuayueHeightFix");

    /** Hexie 的命名空间（转向架 style 判定用）。 */
    private static final String HEXIE_NAMESPACE = "hexie";

    /** 已解析的修正量（米）；{@code NaN} 表示尚未成功解析。 */
    private static double cachedLift = Double.NaN;

    private static boolean appliedLogged;

    private static boolean notReadyWarned;

    private static boolean mismatchWarned;

    private TrainLift() {
    }

    /**
     * 按需修正列车实体位置。原样返回表示「不处理」。
     *
     * @param carriage 车厢（可能为 {@code null}，实体尚未绑定车厢）
     * @param pos      Create 计算出的目标位置
     * @return 修正后的位置，或原位置
     */
    public static Vec3 adjust(Carriage carriage, Vec3 pos) {
        if (pos == null) {
            return null;
        }
        double offset = offsetFor(carriage);
        if (offset == 0.0D) {
            return pos;
        }
        return pos.add(0.0D, offset, 0.0D);
    }

    /** 该车厢当前应施加的高度修正（米，负值 = 压低）。{@code 0} 表示不处理。 */
    public static double offsetFor(Carriage carriage) {
        if (carriage == null) {
            return 0.0D;
        }
        double offset = liftMeters();
        if (offset == 0.0D) {
            return 0.0D;
        }
        if (!isOnTargetTrack(carriage)) {
            return 0.0D;
        }
        if (KuayueHeightConfig.onlyHexieBogey() && !isHexieBogey(carriage)) {
            return 0.0D;
        }
        logAppliedOnce(offset);
        return offset;
    }

    /** 车厢前转向架是否压在目标轨道（默认 Kuayue）上。 */
    public static boolean isOnTargetTrack(Carriage carriage) {
        return isOnTargetTrackEnd(carriage, true);
    }

    /**
     * 指定端（前 / 后转向架）是否压在目标轨道上。
     *
     * <p>与「不兼容判定放宽」共用同一判据，避免两处逻辑不一致。</p>
     */
    public static boolean isOnTargetTrackEnd(Carriage carriage, boolean leading) {
        if (carriage == null) {
            return false;
        }
        String namespace = KuayueHeightConfig.trackNamespace();
        ResourceLocation typeId = null;
        try {
            TravellingPoint point = leading ? carriage.getLeadingPoint() : carriage.getTrailingPoint();
            if (point != null) {
                TrackEdge edge = point.edge;
                TrackMaterial material = edge == null ? null : edge.getTrackMaterial();
                if (material != null && material.trackType != null) {
                    typeId = material.trackType.id;
                }
            }
        } catch (Throwable ignored) {
            // 列车尚未完全初始化时可能出现空值，按「不在目标轨道上」处理
        }
        return typeId != null && namespace.equals(typeId.getNamespace());
    }

    /** 车厢转向架是否属于 Hexie（{@code style.id} 的命名空间为 {@code hexie}）。 */
    private static boolean isHexieBogey(Carriage carriage) {
        try {
            CarriageBogey bogey = carriage.leadingBogey();
            if (bogey == null || bogey.getStyle() == null || bogey.getStyle().id == null) {
                return false;
            }
            return HEXIE_NAMESPACE.equals(bogey.getStyle().id.getNamespace());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static double liftMeters() {
        double cached = cachedLift;
        if (!Double.isNaN(cached)) {
            return cached;
        }
        try {
            if (!KuayueHeightConfig.entityLiftEnabled()) {
                cachedLift = 0.0D;
                LOGGER.info("[KuayueHeightFix] enableEntityLift=false，跳过列车实体高度修正。");
                return 0.0D;
            }
            double base = KuayueHeightConfig.entityLiftMeters();
            // 一致性校验：只校验基准值，额外像素属于玩家有意的微调，不参与告警。
            try {
                double derived = KuayueHeightConfig.kuayueRailHeight() - KuayueHeightConfig.hexieRailHeight();
                if (Math.abs(base - derived) > 0.02D && !mismatchWarned) {
                    mismatchWarned = true;
                    LOGGER.warn("[KuayueHeightFix] entityLiftMeters={} 与推导值 {} 不一致（差 {}），"
                                    + "建议把 entityLiftMeters 设为 {} 或同步修改 hexieRailHeight/kuayueRailHeight",
                            String.format("%.4f", base), String.format("%.4f", derived),
                            String.format("%.4f", Math.abs(base - derived)), String.format("%.4f", derived));
                }
            } catch (Throwable ignored) {
                // 高度配置读取失败不影响主流程
            }
            double extra = KuayueHeightConfig.extraLiftPixels() / 16.0D;
            double value = base + extra;
            cachedLift = value;
            return value;
        } catch (Throwable notReady) {
            if (!notReadyWarned) {
                notReadyWarned = true;
                LOGGER.warn("[KuayueHeightFix] 配置尚未就绪，本次不修正列车高度（稍后自动重试）：{}",
                        notReady.toString());
            }
            return 0.0D;
        }
    }

    /** 首次真正生效时打印一次实证日志，便于在 latest.log 中确认。 */
    private static void logAppliedOnce(double offset) {
        if (appliedLogged) {
            return;
        }
        appliedLogged = true;
        String extra;
        try {
            extra = String.valueOf(KuayueHeightConfig.extraLiftPixels());
        } catch (Throwable notReady) {
            extra = "?";
        }
        LOGGER.info("[KuayueHeightFix] 列车实体高度修正已生效：{} m（entityLiftMeters + {} 像素；"
                        + "仅限 {} 轨道上的 Hexie 转向架）—— 负值表示压低",
                String.format("%+.4f", offset), extra, KuayueHeightConfig.trackNamespace());
    }
}
