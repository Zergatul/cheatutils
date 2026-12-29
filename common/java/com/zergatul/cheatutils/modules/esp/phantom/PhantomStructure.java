package com.zergatul.cheatutils.modules.esp.phantom;

import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.NullMarked;

import java.util.List;

/** Immutable copy of structure boundaries, safe to use from any thread. */
@NullMarked
public record PhantomStructure(String id, AABB box, List<AABB> pieces) {}