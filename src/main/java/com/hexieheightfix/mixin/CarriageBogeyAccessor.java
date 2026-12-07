package com.hexieheightfix.mixin;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.simibubi.create.content.trains.entity.CarriageBogey", remap = false)
public interface CarriageBogeyAccessor {

    @Accessor("type")
    AbstractBogeyBlock<?> heightfix$getType();
}
