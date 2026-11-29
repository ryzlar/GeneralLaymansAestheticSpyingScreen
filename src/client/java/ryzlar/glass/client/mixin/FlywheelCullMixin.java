package ryzlar.glass.client.mixin;

import com.zurrtum.create.client.flywheel.backend.engine.uniform.FrameUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ryzlar.glass.client.render.SpyViewRenderer;

/**
 * Flywheel (in Create Fly) leaves out what is behind something else, by comparing how deep it should be with what was
 * drawn. It works that depth out for a normal camera, but a GLASS view is cut off in front of its terminal, or cropped
 * to a cloak, which changes every depth: machines went missing on the screens. It never does this to what is nearer
 * than its near plane, so in a view everything is. What is out of sight is still left out.
 */
@Mixin(value = FrameUniforms.class, remap = false)
public abstract class FlywheelCullMixin
{
    @ModifyArg(method = "writeCullData", index = 1, require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/zurrtum/create/client/flywheel/backend/engine/uniform/FrameUniforms;writeFloat(JF)J"))
    private static float glass$nothingIsBehindInViews(float nearPlane)
    {
        return SpyViewRenderer.INSTANCE.isRendering() ? 1.0E9F : nearPlane;
    }
}
