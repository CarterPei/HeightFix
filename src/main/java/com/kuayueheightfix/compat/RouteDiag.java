package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.station.GlobalStation;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 时刻表 / 自动驾驶的诊断探针（只读，不改任何状态）。
 *
 * <p>Hexie 的自动路线由 {@code CompatibilityTrainStationState.automaticRouteAvailable} 决定，
 * 链路上任何一环失败都不打日志，所以这里把每一环单独打印出来：</p>
 *
 * <ol>
 *   <li>{@code ScheduleRuntime.tick} 的状态机（是否卡在 IN_TRANSIT、是否暂停/完成）；</li>
 *   <li>{@code Navigation.findPathTo} 的返回值（路线能不能规划出来）；</li>
 *   <li>{@code CreateWaypointSupport.preview} 的预览结果（Hexie 自己的路线预览）；</li>
 *   <li>{@code CreateAutomaticRouteData.observe} 的输入（目的地、剩余距离、预览、发车等待）。</li>
 * </ol>
 *
 * <p>节流：同一列车 2 秒内只输出一次；总开关 {@code [debug] logRouteDiagnostics}。</p>
 */
public final class RouteDiag {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Map<String, Long> LAST_LOG = new ConcurrentHashMap<>();
    private static final long INTERVAL_MS = 2000L;
    private static final String AUTO_KEY = "auto";

    private RouteDiag() {
    }

    public static boolean enabled() {
        return KuayueHeightConfig.routeDiagnostics();
    }

    /** 时刻表状态机：卡在 IN_TRANSIT 且无目的地，就永远不会再规划。 */
    public static void schedule(Train train, Object state, int entry, int entries,
                                boolean paused, boolean completed, GlobalStation destination,
                                int ticksInTransit) {
        if (train == null || !throttle(train, "schedule")) {
            return;
        }
        LOGGER.info("[HeightFix/Diag] 时刻表：状态={} 条目={}/{} 暂停={} 完成={} 目的地={} 在途tick={} {}",
                state, entry, entries, paused, completed, name(destination), ticksInTransit, describe(train));
    }

    /**
     * {@code buildPreview} 自身的返回探针。
     *
     * <p>和 {@link #previewResult} 配合可以把 preview 为 null 的两种原因分开：
     * 只要这里打了日志，就说明 {@code buildPreview} 正常走完（提前 return null，不是异常）；
     * 这里没打而 {@code 路线预览：null} 打了，说明它抛了 {@code RouteInvalidException}
     * 或 {@code IllegalArgumentException} 被 {@code preview} 吞掉。</p>
     */
    public static void previewBuilt(Train train, Object preview) {
        if (train == null || !throttle(train, "previewBuild")) {
            return;
        }
        if (preview != null) {
            LOGGER.info("[HeightFix/Diag] buildPreview 正常返回：站点={} 段数={}",
                    invoke(preview, "station", null), legs(preview));
            return;
        }
        LOGGER.warn("[HeightFix/Diag] buildPreview 正常返回 null —— 不是异常，是内部提前返回（无后续目的地/无可用站台）");
    }

    /**
     * Hexie 车辆运动的每 tick 快照（只读反射，不改任何状态）。
     *
     * <p>这条链是「Hexie 自带驾驶台」的实际执行路径：
     * {@code CompatibilityTrain.tick} → {@code CreateTrainBridge} → {@code AssembledVehicleMotion}
     * → {@code VehicleRuntime.controls} → 约束求解。任何一环为 null 或速度被清零，
     * 驾驶台推杆都不会有位移。这里把每一环单独打出来。</p>
     */
    public static void motion(Object train) {
        if (train == null || !enabled()) {
            return;
        }
        String id = String.valueOf(field(train, "id"));
        if (!throttleKey(id, "motion")) {
            return;
        }
        Object bridge = field(train, "bridge");
        Object motion = bridge == null ? null : field(bridge, "motion");
        Object route = motion == null ? null : field(motion, "route");
        Object runtime = motion == null ? null : field(motion, "runtime");
        Object cab = motion == null ? null : field(motion, "cabControl");
        Object paused = bridge == null ? null : call(bridge, "motionPausedCarriages");
        Object failure = motion == null ? null : field(motion, "lastMotionFailure");
        double speed = asDouble(field(train, "speed"));
        Object carriages = field(train, "carriageIds");
        int count = carriages instanceof List<?> list ? list.size() : -1;
        Object first = carriages instanceof List<?> list && !list.isEmpty() ? list.getFirst() : null;

        double runtimeSpeed = Double.NaN;
        if (runtime != null && first != null) {
            runtimeSpeed = asDouble(call(runtime, "speed", new Class<?>[]{UUID.class}, first));
        }
        String cabInfo = "<none>";
        if (cab != null && first != null) {
            cabInfo = "启用=" + call(cab, "hasEnabledCabModule", new Class<?>[]{UUID.class}, first)
                    + " 手动=" + call(cab, "isManuallyControlled", new Class<?>[]{UUID.class}, first)
                    + " 控制源=" + call(cab, "controlSource", new Class<?>[]{UUID.class}, first);
        }

        LOGGER.info("[HeightFix/Diag] 运动：车厢={} Train.speed={} Runtime.speed={} runtime={} route={} 驾驶台[{}] 暂停车厢={} 上次失败={}",
                count, format(speed), format(runtimeSpeed),
                runtime == null ? "无" : "有",
                route == null ? "无" : "有",
                cabInfo,
                paused instanceof Set<?> set ? set.size() : "<null>",
                failure == null ? "<null>" : failure);
    }

    /**
     * 驾驶台下发的物理指令（{@code VehicleRuntime.controlsForConsist} 入参，只读）。
     *
     * <p>这是「驾驶台推杆」真正变成力的地方：throttle &gt; 0 说明杆的位移已经进了物理层，
     * 车还不动就只能往下查牵引力；throttle 恒 0 说明被告知「不开车」（仲裁/聚合吞掉了）。</p>
     */
    public static void command(Object carriage, Object command) {
        if (carriage == null || command == null || !enabled()) {
            return;
        }
        if (!throttleKey(String.valueOf(carriage), "command")) {
            return;
        }
        LOGGER.info("[HeightFix/Diag] 指令：车厢={} throttle={} brake={}",
                carriage,
                format(asDouble(call(command, "throttle"))),
                format(asDouble(call(command, "brake"))));
    }

    /**
     * 单个转向架的可用牵引力（{@code BogeyDefinition.availableTractionN} 返回值，只读）。
     *
     * <p>字节码事实：{@code tractionPowerW == 0} 时该方法直接返回 0，也就是拖拉机的转向架
     * 无论推多少杆都不产生力。这条探针把「参数里的牵引力/功率」和「最终可用牵引」并排打出来。</p>
     */
    public static void traction(Object bogey, double speed, double multiplier, double available) {
        if (bogey == null || !enabled()) {
            return;
        }
        String model = String.valueOf(invoke(bogey, "modelId", "?"));
        if (!throttleKey(model, "traction")) {
            return;
        }
        Object parameters = invoke(bogey, "parameters", null);
        LOGGER.info("[HeightFix/Diag] 牵引：转向架={} 速度={} 功率倍率={} 参数牵引力={} 参数功率={} 可用牵引={}",
                model, format(speed), format(multiplier),
                format(asDouble(invoke(parameters, "tractionForceN", Double.NaN))),
                format(asDouble(invoke(parameters, "tractionPowerW", Double.NaN))),
                format(available));
    }

    /** {@code findNext} 入口：这次是按哪个方向、从哪个端点去找站台。 */
    public static void findNextEnter(Train train, int direction, Object origin, Object instruction) {
        if (train == null || !throttle(train, "findNextEnter")) {
            return;
        }
        Object navigation = invoke(train, "navigation", null);
        LOGGER.info("[HeightFix/Diag] findNext 入口：方向={} Train.speed={} currentlyBackwards={} "
                        + "nav目的地={} 在后方={} 原点=edge{} 指令={}",
                direction, format(train.speed),
                invoke(train, "currentlyBackwards", null),
                invoke(navigation, "destination", null),
                invoke(navigation, "destinationBehindTrain", null),
                invoke(origin, "edge", null) == null ? "<null>" : "有",
                instruction == null ? "<null>" : instruction.getClass().getSimpleName());
    }

    /** {@code findNext} 内部 {@code findPathTo} 的返回：null 即「路线没规划出来」。 */
    public static void findNextPath(Train train, int candidates, DiscoveredPath path) {
        if (train == null || !throttle(train, "findNextPath")) {
            return;
        }
        if (path == null) {
            LOGGER.warn("[HeightFix/Diag] findNext 规划：候选={} → 无路线", candidates);
            return;
        }
        LOGGER.info("[HeightFix/Diag] findNext 规划：候选={} → 距离={} 目的地={}",
                candidates, format(path.distance), name(path.destination));
    }

    /** {@code buildPreview} 的第 {@code ordinal} 个出口：命中哪个提前返回。 */
    public static void previewExit(Train train, int ordinal, String reason) {
        if (train == null || !throttle(train, "previewExit#" + ordinal)) {
            return;
        }
        LOGGER.warn("[HeightFix/Diag] buildPreview 出口#{}：{}  {}", ordinal, reason, describe(train));
    }

    /** Hexie 的路线预览：null 表示 buildPreview 提前返回，或异常被它自己吞掉。 */
    public static void previewResult(Train train, Object preview) {
        if (train == null || !throttle(train, "preview")) {
            return;
        }
        if (preview == null) {
            LOGGER.warn("[HeightFix/Diag] 路线预览：null（buildPreview 提前返回，或 RouteInvalid/IllegalArgument 被吞掉）");
            return;
        }
        LOGGER.info("[HeightFix/Diag] 路线预览：站点={} 距离={} 阻塞={} 段数={}",
                invoke(preview, "station", null),
                format(asDouble(invoke(preview, "stationDistance", Double.NaN))),
                invoke(preview, "blocked", null),
                legs(preview));
    }

    /** {@code findPathTo(ArrayList, double)}：候选站个数 + 结果。 */
    public static void pathList(Train train, int candidates, DiscoveredPath path) {
        if (train == null || !throttle(train, "pathList")) {
            return;
        }
        if (path == null) {
            LOGGER.warn("[HeightFix/Diag] 规划(候选站)：候选={} → 无路线", candidates);
            return;
        }
        LOGGER.info("[HeightFix/Diag] 规划(候选站)：候选={} → 站点={} 段数={} 距离={}",
                candidates, path.destination == null ? "<null>" : path.destination.name,
                path.path == null ? -1 : path.path.size(), format(path.distance));
    }

    /** {@code findPathTo(GlobalStation, double)}：单站规划结果。 */
    public static void pathResult(Train train, GlobalStation target, DiscoveredPath path) {
        if (train == null || !throttle(train, "path")) {
            return;
        }
        if (path == null) {
            LOGGER.warn("[HeightFix/Diag] 规划(单站)：目标={} → 无路线", name(target));
            return;
        }
        LOGGER.info("[HeightFix/Diag] 规划(单站)：目标={} → 段数={} 距离={}",
                name(target), path.path == null ? -1 : path.path.size(), format(path.distance));
    }

    /** {@code Navigation.startNavigation}：返回值 -1 表示路线没被接管。 */
    public static void started(Train train, DiscoveredPath path, double distance) {
        if (train == null || !throttle(train, "started")) {
            return;
        }
        LOGGER.info("[HeightFix/Diag] 导航启动：段数={} 返回值={} 目标={}",
                path == null || path.path == null ? -1 : path.path.size(),
                format(distance),
                path == null || path.destination == null ? "<null>" : path.destination.name);
    }

    /** {@code CreateAutomaticRouteData.observe} 的输入快照。 */
    public static void observeInputs(Train train, Object destination, double distanceToDestination,
                                     boolean graphPresent, Object preview, boolean waitingDeparture) {
        if (train == null || !throttle(train, "observe")) {
            return;
        }
        LOGGER.info("[HeightFix/Diag] 观察输入：目的地={} 剩余={} 图={} 预览={} 发车等待={} {}",
                destination instanceof GlobalStation station ? name(station) : String.valueOf(destination),
                format(distanceToDestination),
                graphPresent ? "有" : "无",
                preview == null ? "无" : "有",
                waitingDeparture,
                describe(train));
    }

    /** Hexie 自动路线的两级判定结果（信号预留 / 自动路线数据）。 */
    public static void autoRoute(String stage, boolean available) {
        if (!enabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - LAST_LOG.computeIfAbsent(AUTO_KEY, key -> 0L) < INTERVAL_MS) {
            return;
        }
        LAST_LOG.put(AUTO_KEY, now);
        if (available) {
            LOGGER.info("[HeightFix/Diag] 自动路线[{}]：可用", stage);
        } else {
            LOGGER.warn("[HeightFix/Diag] 自动路线[{}]：不可用（{}）", stage, hint(stage));
        }
    }

    private static String hint(String stage) {
        if ("信号预留".equals(stage)) {
            return "前方没有可用信号区间；对照同批「路线预览 / 观察输入」";
        }
        return "看同批「观察输入」：目的地空=没规划到站；预览无=Hexie 预览失败；都有仍是 false=被信号或阻塞拦住";
    }

    private static boolean throttle(Train train, String channel) {
        if (!enabled()) {
            return false;
        }
        return throttleKey(String.valueOf(train.id), channel);
    }

    private static boolean throttleKey(String ownerKey, String channel) {
        if (!enabled()) {
            return false;
        }
        long now = System.currentTimeMillis();
        String key = ownerKey + "#" + channel;
        Long previous = LAST_LOG.get(key);
        if (previous != null && now - previous < INTERVAL_MS) {
            return false;
        }
        LAST_LOG.put(key, now);
        return true;
    }

    /** 逐级查字段（含父类），找不到返回 null；只读。 */
    private static Object field(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field found = type.getDeclaredField(name);
                found.setAccessible(true);
                return found.get(target);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    /** 无参调用，失败返回 null；只读。 */
    private static Object call(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(name);
            method.setAccessible(true);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 带参调用（按声明类型精确匹配接口方法），失败返回 null；只读。 */
    private static Object call(Object target, String name, Class<?>[] parameterTypes, Object... args) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(name, parameterTypes);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String name(GlobalStation station) {
        return station == null ? "<null>" : station.name;
    }

    private static String format(double value) {
        return Double.isFinite(value) ? String.format("%.3f", value) : String.valueOf(value);
    }

    private static double asDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    private static Object invoke(Object target, String name, Object fallback) {
        try {
            Method method = target.getClass().getMethod(name);
            method.setAccessible(true);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int legs(Object preview) {
        Object value = invoke(preview, "legs", null);
        return value instanceof List<?> list ? list.size() : -1;
    }

    /** 说明这列车是「谁的车」：每个车厢的转向架 id + 归属。 */
    private static String describe(Train train) {
        StringBuilder out = new StringBuilder("转向架=");
        train.carriages.forEach(carriage -> {
            if (carriage.leadingBogey() == null || carriage.leadingBogey().getStyle() == null
                    || carriage.leadingBogey().getStyle().id == null) {
                return;
            }
            out.append(carriage.leadingBogey().getStyle().id)
                    .append(KuayueTrackTypes.isHexieStyle(carriage.leadingBogey().getStyle()) ? "(hexie)" : "(other)")
                    .append(' ');
        });
        return out.toString().trim();
    }
}
