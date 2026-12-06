package com.kuayueheightfix.mixin;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 只读访问 {@code CarriageBogey.type}（Create 里是包级私有字段）。
 *
 * <p>{@code Carriage.isOnIncompatibleTrack()} 的语义是「前转向架不兼容 || 后转向架不兼容」，
 * 要逐端复算就必须拿到该端的 {@link AbstractBogeyBlock} 实现；但 {@code type} 没有公开 getter。</p>
 *
 * <p>方法名带本模组前缀，避免与姊妹模组 HeightFix 的同名 {@code @Accessor} 冲突
 * （两个模组可以共存于同一实例，各自给同一个目标类加一个访问器接口）。</p>
 */
@Mixin(targets = "com.simibubi.create.content.trains.entity.CarriageBogey", remap = false)
public interface CarriageBogeyAccessor {

    @Accessor("type")
    AbstractBogeyBlock<?> kuayuefix$getType();
}
