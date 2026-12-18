package com.zergatul.cheatutils.clienttest.mixins;

import com.zergatul.cheatutils.concurrent.EventExecutor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.ArrayBlockingQueue;

@Mixin(EventExecutor.class)
public interface EventExecutorAccessor {

    @Accessor("queue")
    ArrayBlockingQueue<Runnable> getQueue_Test();
}