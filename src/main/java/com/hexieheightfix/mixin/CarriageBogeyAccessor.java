package com.hexieheightfix.mixin;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 只读访问 {@code CarriageBogey.type}（Create 里是包级私有字段）。
 *
 * <p><b>为什么需要：</b>{@code Carriage.isOnIncompatibleTrack()} 是
 * 「前转向架不兼容 || 后转向架不兼容」，要逐端复算就必须拿到该端的
 * {@link AbstractBogeyBlock} 实现；但 {@code type} 字段没有公开 getter，
 * 直接引用会在 javac 阶段报「type 在 CarriageBogey 中不是公共的」。</p>
 *
 * <p>用 Mixin 的 {@code @Accessor} 生成一个只读访问器，比反射稳定、也比
 * 逐个硬编码 7 个 Kuayue 类更通用。纯读取，不写入任何字段。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.CarriageBogey", remap = false)
public interface CarriageBogeyAccessor {

    @Accessor("type")
    AbstractBogeyBlock<?> heightfix$getType();
}
