package com.hexieheightfix.mixin;

import com.hexieheightfix.compat.HexieTrackTypes;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 轨道类型（TrackType）兼容 Mixin —— 解决「列车在 Hexie 轨道上只能爬行 / 根本开不上去」。
 *
 * <p>这里有<b>两个互相独立</b>的根因，都在 {@code AbstractBogeyBlock} 上：</p>
 *
 * <h2>1. 行驶判定：引用比较必然不等</h2>
 * <pre>
 * // AbstractBogeyBlock.isOnIncompatibleTrack(Carriage, boolean)  —— 字节码 63: if_acmpeq
 * TrackEdge edge = leading ? carriage.getLeadingPoint().edge : carriage.getTrailingPoint().edge;
 * if (edge == null) return false;
 * return edge.getTrackMaterial().trackType != getTrackType(bogey.getStyle());
 * </pre>
 * <p>Hexie 自己 {@code new} 了一个 TrackType 实例（{@code hexie:standard}），
 * 与 Create 的 {@code TrackMaterial.TrackType.STANDARD}（{@code create:standard}）是<b>两个对象</b>，
 * 引用比较必然不等 → 判定不兼容。后果（{@code Train.tick} 字节码确认）：</p>
 * <pre>
 * flag = carriage.blocked || carriage.isOnIncompatibleTrack();
 * if (flag) { speed = 0; navigation.cancelNavigation(); status.endOfTrack(); }
 * </pre>
 *
 * <h2>2. 寻路集合：只含自家类型，Hexie 轨道永远不可达</h2>
 * <pre>
 * // AbstractBogeyBlock.getValidPathfindingTypes(BogeyStyle)
 * return ImmutableSet.of(getTrackType(style));      // 只有自家 TrackType
 *
 * // Navigation.&lt;init&gt;
 * types.addAll(首节车厢.leadingBogey().type.getValidPathfindingTypes(style));
 * types.retainAll(其余车厢...);                      // 取交集
 * </pre>
 * <p>这个集合里没有 {@code hexie:standard}，所以导航不会把 Hexie 轨道规划进路线，
 * 列车表现为「开一点就停」、「到了 Hexie 轨道就走不动」。<b>只放宽第 1 条是不够的。</b></p>
 *
 * <p><b>修复方式：</b>两条都只做「放宽」，不修改轨道形状、材质、转向架或列车存档数据；
 * 判别依据一律是 {@code trackType.id} 的命名空间字符串，不依赖 Hexie 的任何类。</p>
 *
 * <p><b>⚠️ v0.3.5 补充（实测已证伪一半）：</b>Kuayue 的 7 个 {@code *BogeyBlock} 把这两个方法
 * 全部覆写且<b>不调用父类</b>，因此本类对 Kuayue 转向架<b>一次都不会执行</b>：</p>
 * <ul>
 *   <li>「行驶判定」改由 {@link CarriageIncompatibleMixin}（Carriage 层，无人覆写）接管；</li>
 *   <li>「寻路集合」改由 {@link NavigationPathfindingMixin}（{@code Navigation.search} 调用点）接管。</li>
 * </ul>
 * <p>本类仅对<b>没有覆写</b>这两方法的转向架（Create 自家、部分 addon）继续生效，属兜底。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.bogey.AbstractBogeyBlock", remap = false)
public abstract class BogeyCompatibilityMixin {

    @Unique
    private static final Logger HEIGHTFIX_LOG = LoggerFactory.getLogger("HeightFix");

    @Unique
    private static final String HEIGHTFIX_NAMESPACE = "hexie";

    @Unique
    private static boolean heightfix$compatLogged;

    @Unique
    private static boolean heightfix$pathLogged;

    @Unique
    private static boolean heightfix$diagLogged;

    /**
     * 放宽「不兼容轨道」判定：轨道类型命名空间为 {@code hexie} 时，改判为兼容。
     *
     * @param carriage 车厢
     * @param leading  是否为前转向架
     * @param cir      返回值回调
     */
    @Inject(method = "isOnIncompatibleTrack", at = @At("RETURN"), cancellable = true)
    private void heightfix$treatHexieTrackAsCompatible(Carriage carriage, boolean leading,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (!heightfix$diagLogged) {
            heightfix$diagLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 兼容判定首次调用：{}（供核对 Hexie 轨道是否被判为不兼容）",
                    heightfix$describe(carriage, leading, cir.getReturnValue()));
        }
        if (!cir.getReturnValue().booleanValue()) {
            return;
        }
        TrackEdge edge = heightfix$edgeOf(carriage, leading);
        if (edge == null) {
            return;
        }
        TrackMaterial material = edge.getTrackMaterial();
        if (material == null || material.trackType == null) {
            return;
        }
        ResourceLocation typeId = material.trackType.id;
        if (typeId == null || !HEIGHTFIX_NAMESPACE.equals(typeId.getNamespace())) {
            return;
        }
        cir.setReturnValue(Boolean.FALSE);
        if (!heightfix$compatLogged) {
            heightfix$compatLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已放宽 Hexie 轨道的兼容判定：{} 在 {} 上不再被视为不兼容"
                            + "（Create/Kuayue 转向架可正常行驶）",
                    heightfix$bogeyStyle(carriage), typeId);
        }
    }

    /**
     * 把 Hexie 的轨道类型并入「可寻路类型」集合，否则导航永远不会把 Hexie 轨道规划进路线。
     *
     * <p>返回 {@code ImmutableSet}，因此必须构造新集合并 {@code setReturnValue}。</p>
     */
    @Inject(method = "getValidPathfindingTypes", at = @At("RETURN"), cancellable = true)
    private void heightfix$extendPathfindingTypes(BogeyStyle style,
                                                  CallbackInfoReturnable<Set<TrackMaterial.TrackType>> cir) {
        Set<TrackMaterial.TrackType> original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        Set<TrackMaterial.TrackType> hexieTypes = HexieTrackTypes.all();
        if (hexieTypes.isEmpty()) {
            return;
        }
        Set<TrackMaterial.TrackType> extended = null;
        for (TrackMaterial.TrackType type : hexieTypes) {
            if (original.contains(type)) {
                continue;
            }
            if (extended == null) {
                extended = new LinkedHashSet<>(original);
            }
            extended.add(type);
        }
        if (extended == null) {
            return;
        }
        cir.setReturnValue(Collections.unmodifiableSet(extended));
        if (!heightfix$pathLogged) {
            heightfix$pathLogged = true;
            HEIGHTFIX_LOG.info("[HeightFix] 已把 Hexie 轨道类型并入寻路集合：{} + {}（转向架 {}）",
                    original, hexieTypes, style == null ? "?" : style.id);
        }
    }

    @Unique
    private static TrackEdge heightfix$edgeOf(Carriage carriage, boolean leading) {
        if (carriage == null) {
            return null;
        }
        TravellingPoint point = leading ? carriage.getLeadingPoint() : carriage.getTrailingPoint();
        return point == null ? null : point.edge;
    }

    @Unique
    private static String heightfix$bogeyStyle(Carriage carriage) {
        try {
            if (carriage == null || carriage.leadingBogey() == null
                    || carriage.leadingBogey().getStyle() == null) {
                return "?";
            }
            ResourceLocation id = carriage.leadingBogey().getStyle().id;
            return id == null ? "?" : id.toString();
        } catch (Throwable ignored) {
            return "?";
        }
    }

    @Unique
    private static String heightfix$describe(Carriage carriage, boolean leading, Boolean verdict) {
        StringBuilder sb = new StringBuilder();
        sb.append("轨道");
        if (leading) {
            sb.append("前");
        } else {
            sb.append("后");
        }
        sb.append("端");
        try {
            TrackEdge edge = heightfix$edgeOf(carriage, leading);
            TrackMaterial material = edge == null ? null : edge.getTrackMaterial();
            if (material == null) {
                sb.append(" <无轨道>");
            } else {
                sb.append(" 材质=").append(material.id);
                sb.append(" 类型=").append(material.trackType == null ? "?" : material.trackType.id);
            }
            sb.append(" 转向架=").append(heightfix$bogeyStyle(carriage));
            sb.append(" 原判定=").append(verdict);
        } catch (Throwable failure) {
            sb.append(" <读取失败: ").append(failure).append('>');
        }
        return sb.toString();
    }
}
