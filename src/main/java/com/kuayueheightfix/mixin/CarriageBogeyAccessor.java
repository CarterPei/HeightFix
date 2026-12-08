package com.kuayueheightfix.mixin;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.simibubi.create.content.trains.entity.CarriageBogey", remap = false)
public interface CarriageBogeyAccessor {

    /** 读取包私有字段 {@code CarriageBogey.type}（Create 未提供 getter）。 */
    @Accessor("type")
    AbstractBogeyBlock<?> heightfix$getType();
}
