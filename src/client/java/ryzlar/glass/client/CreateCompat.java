package ryzlar.glass.client;

import com.zurrtum.create.client.flywheel.api.visualization.VisualizationManager;
import com.zurrtum.create.client.flywheel.lib.visualization.VisualizationHelper;
import com.zurrtum.create.client.infrastructure.model.BracketedKineticBlockModel;
import com.zurrtum.create.client.infrastructure.model.EmptyModel;
import com.zurrtum.create.client.infrastructure.model.LargeWaterWheelModel;
import com.zurrtum.create.client.infrastructure.model.WrapperBlockStateModel;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import ryzlar.glass.Glass;
import ryzlar.glass.client.render.CloakHider;
import ryzlar.glass.client.render.CloakWall;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;

/**
 * Create Fly (Create for newer Fabric versions). Its built-in Flywheel draws the moving parts of its machines, whole
 * contraptions, and the game's own chests, minecarts and the like from its own list: not in the chunks, and not one by
 * one. So what a cloak hides is taken off that list here (and put back after), and the stand-ins in a holo cube's
 * simulation, which are never on it, are drawn by Create's normal renderers. What Flywheel needs for drawing a GLASS view
 * is in the Flywheel mixins.
 * <p>
 * All of Create's classes are in {@link Internals}, which is only touched when Create Fly is installed. If another
 * version changed them, this switches itself off instead of crashing.
 */
public final class CreateCompat
{
    private static volatile boolean on = RendererMods.createFly();
    /** The game's own thread is drawing a holo cube's stand-ins: Create's normal renderers draw them, not Flywheel. */
    private static volatile boolean drawingStandIns;

    private CreateCompat() {}

    private static void fail(Throwable e)
    {
        on = false;
        Glass.LOGGER.warn("GLASS does not know this version of Create Fly: its machines may not look right in cloaks and holo cubes", e);
    }

    /** True for a moving contraption (on a bearing, a piston, a train): its box is far bigger than what it is made of. */
    public static boolean isContraption(Entity entity)
    {
        if(!on)
        {
            return false;
        }
        try
        {
            return Internals.isContraption(entity);
        }
        catch(LinkageError | RuntimeException e)
        {
            fail(e);
            return false;
        }
    }

    /**
     * True for a block (a shaft, a cogwheel, a crushing wheel) that Create leaves to Flywheel or its block entity
     * renderer to draw in the world, though its model, asked for outside the world, has all of it.
     */
    public static boolean drawnByBlockEntity(BlockState state)
    {
        if(!on)
        {
            return false;
        }
        try
        {
            return Internals.drawnByBlockEntity(state);
        }
        catch(LinkageError | RuntimeException e)
        {
            fail(e);
            return false;
        }
    }

    public static void setDrawingStandIns(boolean drawing)
    {
        drawingStandIns = drawing;
    }

    /** Only true on the game's own thread: Flywheel's threads ask the same, about the real world. */
    public static boolean isDrawingStandIns()
    {
        return drawingStandIns && Minecraft.getInstance().isSameThread();
    }

    /**
     * True if Flywheel is not to draw this block entity or entity now, as a cloak hides it. Also asked by the chunk
     * builders, from their own threads; block entities they found come back as their chunk is built again.
     */
    public static boolean holdBack(Object object)
    {
        if(!on || !isHidden(object))
        {
            return false;
        }
        if(Minecraft.getInstance().isSameThread())
        {
            Internals.HIDDEN.add(object);
        }
        return true;
    }

    private static boolean isHidden(Object object)
    {
        if(!CloakHider.hidesAnything())
        {
            return false;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if(object instanceof BlockEntity blockEntity)
        {
            BlockPos pos = blockEntity.getBlockPos();
            return blockEntity.getLevel() == level && CloakHider.state(pos.getX(), pos.getY(), pos.getZ()) != null;
        }
        return object instanceof Entity entity && entity.level() == level && CloakWall.hidesWhole(entity);
    }

    /** Each tick, once it is known what the cloaks hide: takes what is newly hidden off Flywheel's list, puts the rest back. */
    public static void tick(ClientLevel level)
    {
        if(!on)
        {
            return;
        }
        try
        {
            Internals.tick(level);
        }
        catch(LinkageError | RuntimeException e)
        {
            fail(e);
        }
    }

    /** The world is gone, and Flywheel's list with it. */
    public static void clear()
    {
        if(on)
        {
            Internals.HIDDEN.clear();
        }
    }

    private static final class Internals
    {
        /** The block entities and entities kept off Flywheel's list. Only for the game's own thread. */
        static final Set<Object> HIDDEN = Collections.newSetFromMap(new IdentityHashMap<>());

        static boolean isContraption(Entity entity)
        {
            return entity instanceof AbstractContraptionEntity;
        }

        static boolean drawnByBlockEntity(BlockState state)
        {
            BlockStateModel model = WrapperBlockStateModel.unwrapCompat(Minecraft.getInstance().getBlockRenderer().getBlockModel(state));
            return model instanceof BracketedKineticBlockModel || model instanceof EmptyModel || model instanceof LargeWaterWheelModel;
        }

        static void tick(ClientLevel level)
        {
            boolean hides = CloakHider.hidesAnything();
            if(!hides && HIDDEN.isEmpty())
            {
                return;
            }
            VisualizationManager manager = VisualizationManager.get(level);
            if(manager == null)
            {
                HIDDEN.clear(); //Flywheel is off (a shader pack): it starts with an empty list again
                return;
            }
            for(Iterator<Object> it = HIDDEN.iterator(); it.hasNext();)
            {
                Object object = it.next();
                if(object instanceof BlockEntity blockEntity)
                {
                    if(blockEntity.isRemoved() || blockEntity.getLevel() != level)
                    {
                        it.remove();
                    }
                    else if(!isHidden(blockEntity))
                    {
                        it.remove();
                        manager.blockEntities().queueAdd(blockEntity);
                    }
                }
                else if(object instanceof Entity entity)
                {
                    if(entity.isRemoved() || entity.level() != level)
                    {
                        it.remove();
                    }
                    else if(!isHidden(entity))
                    {
                        it.remove();
                        manager.entities().queueAdd(entity);
                    }
                }
            }
            if(!hides)
            {
                return;
            }
            for(CloakHider.Hidden part : CloakHider.parts())
            {
                for(int cx = part.minX() >> 4; cx <= part.minX() + part.sizeX() - 1 >> 4; cx++)
                {
                    for(int cz = part.minZ() >> 4; cz <= part.minZ() + part.sizeZ() - 1 >> 4; cz++)
                    {
                        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                        if(chunk == null)
                        {
                            continue;
                        }
                        for(BlockEntity blockEntity : chunk.getBlockEntities().values())
                        {
                            if(isHidden(blockEntity) && VisualizationHelper.canVisualize(blockEntity) && HIDDEN.add(blockEntity))
                            {
                                manager.blockEntities().queueRemove(blockEntity);
                            }
                        }
                    }
                }
            }
            for(Entity entity : level.entitiesForRendering())
            {
                if(VisualizationHelper.canVisualize(entity) && isHidden(entity) && HIDDEN.add(entity))
                {
                    manager.entities().queueRemove(entity);
                }
            }
        }
    }
}
