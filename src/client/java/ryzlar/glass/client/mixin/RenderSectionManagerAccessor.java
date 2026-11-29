package ryzlar.glass.client.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.ArrayDeque;
import java.util.Map;

/** The sections Sodium is to build next, by how long that can wait (see SodiumWorldRendererMixin). */
@Mixin(value = RenderSectionManager.class, remap = false)
public interface RenderSectionManagerAccessor
{
    @Accessor("taskLists")
    Map<TaskQueueType, ArrayDeque<RenderSection>> glass$getTaskLists();
}
