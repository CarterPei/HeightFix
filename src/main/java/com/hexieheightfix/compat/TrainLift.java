package com.hexieheightfix.compat;

import com.hexieheightfix.config.TrackHeightConfig;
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
 * 列车实体抬升解析器。
 *
 * <p><b>为什么需要它（实测证据，v0.3.2 修正）：</b>Hexie 的轨道使用自定义 OBJ 模型，
 * 钢轨顶面在方块内 <b>0.75</b>（= 3/4 方块，建立者实测）；Kuayue 轨道为 <b>0.375</b>
 * （= 3/8 方块），而 Create 列车在 Kuayue 轨道上视觉正常，说明列车位置对应的基准
 * 就是 0.375。于是外来转向架在 Hexie 轨道上的下沉量 = {@code 0.75 - 0.375 = 0.375} 方块。</p>
 *
 * <p>（v0.3.0/v0.3.1 曾用 {@code 0.1574}，来自 Hexie OBJ 顶点 {@code y=0.5} 与 Create
 * {@code x_ortho.json} 的 {@code 5.48125/16=0.342578} 之差。该值只覆盖了一部分实际下沉，
 * 实机表现为「仍轻微陷进钢轨」，故以实测高度差 0.375 为准。）</p>
 *
 * <p><b>再抬 1 像素：</b>按实机反馈，在高度差之外再抬 <b>1 像素</b>
 * （{@code extraLiftPixels=1}，1 像素 = 1/16 方块），实际抬升
 * {@code 0.375 + 0.0625 = 0.4375} 米。改这个值比改小数更直观，负值即下压。</p>
 *
 * <p>Create 列车的位置由<b>轨道曲线</b>（{@code TravellingPoint#getPosition}）决定，
 * 完全不读轨道模型，因此任何列车在 Hexie 轨道上都会比钢轨低这一段高度。
 * 反过来，修改 {@code surfaceHeight} / {@code heightIncrease} 只影响 Hexie 自己的
 * overlay 与碰撞箱，<b>不会改变已放置轨道的模型外观</b>（v0.2.x 实测确认），
 * 所以只能从「抬升列车实体」入手。</p>
 *
 * <p><b>判别方式：</b>只抬升「位于 Hexie 轨道上」且「转向架不是 Hexie 自家」的车厢。
 * 轨道判定用 {@code TrackMaterial#trackType#id} 的命名空间，
 * 因为 Hexie 在 {@code CreateRailwayBackend.material(...)} 里用的是它自己的
 * {@code CreateRailwayTrackType.STANDARD}（{@code hexie:standard}），
 * 与 Create 的 {@code create:standard} 是不同的对象、但命名空间可区分。</p>
 */
public final class TrainLift {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    /** Hexie 的命名空间。 */
    private static final String HEXIE_NAMESPACE = "hexie";

    /** 已解析的抬升量（米）；{@code NaN} 表示尚未成功解析。 */
    private static double cachedLift = Double.NaN;

    private static boolean appliedLogged;

    private static boolean notReadyWarned;

    private static boolean mismatchWarned;

    private TrainLift() {
    }

    /**
     * 把列车实体位置按需抬升。原样返回时表示「不处理」。
     *
     * @param carriage 车厢（可能为 {@code null}，实体尚未绑定车厢）
     * @param pos      Create 计算出的目标位置
     * @return 抬升后的位置，或原位置
     */
    public static Vec3 adjust(Carriage carriage, Vec3 pos) {
        if (pos == null) {
            return null;
        }
        double lift = offsetFor(carriage);
        if (lift == 0.0D) {
            return pos;
        }
        return pos.add(0.0D, lift, 0.0D);
    }

    /**
     * 该车厢当前应抬升的高度（米）。{@code 0} 表示不抬升。
     */
    public static double offsetFor(Carriage carriage) {
        if (carriage == null) {
            return 0.0D;
        }
        double lift = liftMeters();
        if (lift == 0.0D) {
            return 0.0D;
        }
        if (!isOnHexieTrack(carriage)) {
            return 0.0D;
        }
        if (onlyForeignBogey() && isHexieBogey(carriage)) {
            return 0.0D;
        }
        logAppliedOnce(lift);
        return lift;
    }

    /**
     * 车厢是否位于 Hexie 轨道上（看前转向架所在边的材质类型）。
     *
     * <p>公共方法：列车抬升与「不兼容轨道」判定放宽共用同一判据，避免两处逻辑不一致。</p>
     */
    public static boolean isOnHexieTrack(Carriage carriage) {
        return isOnHexieTrackEnd(carriage, true);
    }

    /**
     * 指定端（前 / 后转向架）是否压在 Hexie 轨道上。
     *
     * <p><b>为什么需要按端判断：</b>{@code Carriage.isOnIncompatibleTrack()} 的字节码是
     * 「前转向架不兼容 <b>或</b> 后转向架不兼容」，两端各查一次。只按前端放宽时，
     * 「前端已上 Hexie、后端仍在 Kuayue」的车厢会被后端判为不兼容 —— 列车在材质接缝处
     * 依旧被 {@code Train.tick} 清零速度，表现为「卡在接缝上 / 过缝一顿一顿」。</p>
     *
     * @param carriage 车厢，可为 {@code null}
     * @param leading  {@code true} 查前转向架，{@code false} 查后转向架
     * @return 该端是否位于命名空间为 {@code hexie} 的轨道类型上
     */
    public static boolean isOnHexieTrackEnd(Carriage carriage, boolean leading) {
        if (carriage == null) {
            return false;
        }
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
            // 列车尚未完全初始化时可能出现空值，按「不在 Hexie 轨道上」处理
        }
        return typeId != null && HEXIE_NAMESPACE.equals(typeId.getNamespace());
    }

    /**
     * 车厢转向架是否属于 Hexie（{@code style.id} 命名空间为 {@code hexie}）。
     */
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
            if (!TrackHeightConfig.entityLiftEnabled()) {
                cachedLift = 0.0D;
                LOGGER.info("[HeightFix] enableEntityLift=false，跳过列车实体抬升。");
                return 0.0D;
            }
            double base = TrackHeightConfig.entityLiftMeters();
            // 一致性校验：只校验「高度差基准值」，额外像素是玩家有意的微调，不参与告警。
            try {
                double derived = TrackHeightConfig.hexieRailHeight() - TrackHeightConfig.kuayueRailHeight();
                if (Math.abs(base - derived) > 0.02D && !mismatchWarned) {
                    mismatchWarned = true;
                    LOGGER.warn("[HeightFix] entityLiftMeters={} 与实测高度差 {} 不一致（差 {}），"
                                    + "建议把 entityLiftMeters 设为 {} 或同步修改 hexieRailHeight/kuayueRailHeight",
                            String.format("%.4f", base), String.format("%.4f", derived),
                            String.format("%.4f", Math.abs(base - derived)), String.format("%.4f", derived));
                }
            } catch (Throwable ignored) {
                // 高度配置读取失败不影响主流程
            }
            double extra = TrackHeightConfig.extraLiftPixels() / 16.0D;
            double value = base + extra;
            cachedLift = value;
            return value;
        } catch (Throwable notReady) {
            if (!notReadyWarned) {
                notReadyWarned = true;
                LOGGER.warn("[HeightFix] 配置尚未就绪，本次不抬升列车（稍后自动重试）：{}", notReady.toString());
            }
            return 0.0D;
        }
    }

    private static boolean onlyForeignBogey() {
        try {
            return TrackHeightConfig.onlyForeignBogey();
        } catch (Throwable notReady) {
            return true;
        }
    }

    /**
     * 首次真正抬升时打印一次实证日志，便于在 latest.log 中确认生效。
     */
    private static void logAppliedOnce(double lift) {
        if (appliedLogged) {
            return;
        }
        appliedLogged = true;
        String extra;
        try {
            extra = String.valueOf(TrackHeightConfig.extraLiftPixels());
        } catch (Throwable notReady) {
            extra = "?";
        }
        LOGGER.info("[HeightFix] 列车实体抬升已生效：+{} m（entityLiftMeters + {} 像素；仅限 Hexie 轨道上的外来转向架）",
                String.format("%.4f", lift), extra);
    }
}
