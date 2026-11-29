package ryzlar.glass.client.mixin;

import com.zurrtum.create.client.flywheel.backend.engine.EngineImpl;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ryzlar.glass.client.render.SpyCamera;

/**
 * Flywheel (in Create Fly) keeps everything relative to a centre near the camera; once the camera is more than 256
 * blocks from it, it moves the centre and makes everything it draws again. With a terminal that far away it would go
 * back and forth between the view and the player each frame, so the centre only goes by the player.
 */
@Mixin(value = EngineImpl.class, remap = false)
public abstract class FlywheelEngineMixin
{
    @ModifyVariable(method = "updateRenderOrigin", at = @At("HEAD"), argsOnly = true, require = 0)
    private Camera glass$centreOnPlayer(Camera camera)
    {
        return camera instanceof SpyCamera ? Minecraft.getInstance().gameRenderer.getMainCamera() : camera;
    }
}
