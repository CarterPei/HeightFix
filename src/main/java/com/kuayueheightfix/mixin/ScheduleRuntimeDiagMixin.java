package com.kuayueheightfix.mixin;

import com.kuayueheightfix.compat.RouteDiag;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 时刻表状态机探针（只读）。
 *
 * <p>{@code ScheduleRuntime.tick} 的早退条件里有一条最致命：
 * {@code state == IN_TRANSIT} 时直接 return，不再重新规划。只要目的地被清空
 * （路线失效、迁移、重连都会），状态就永久卡在 IN_TRANSIT，表现为「时刻表设好了但车不动」。
 * 这里把状态、条目下标、暂停/完成、目的地逐项打出来。</p>
 */
@Mixin(value = ScheduleRuntime.class, remap = false)
public abstract class ScheduleRuntimeDiagMixin {

    @Shadow
    public Train train;

    @Shadow
    public Schedule schedule;

    @Shadow
    public boolean paused;

    @Shadow
    public boolean completed;

    @Shadow
    public int currentEntry;

    @Shadow
    public ScheduleRuntime.State state;

    @Shadow
    public int ticksInTransit;

    @Inject(method = "tick(Lnet/minecraft/world/level/Level;)V", at = @At("HEAD"), remap = false)
    private void heightfix$logState(CallbackInfo ci) {
        RouteDiag.schedule(train, state, currentEntry, schedule == null ? -1 : schedule.entries.size(),
                paused, completed, train == null ? null : train.navigation.destination, ticksInTransit);
    }
}
