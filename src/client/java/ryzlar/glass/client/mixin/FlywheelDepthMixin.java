package ryzlar.glass.client.mixin;

import com.zurrtum.create.client.flywheel.backend.engine.indirect.DepthPyramid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ryzlar.glass.client.render.SpyViewRenderer;

/**
 * A GLASS view does not use the depths Flywheel gathers (see FlywheelCullMixin), so it does not gather them: that saves
 * the work, and making its texture again for each view's size and back.
 */
@Mixin(value = DepthPyramid.class, remap = false)
public abstract class FlywheelDepthMixin
{
    @Shadow
    public int pyramidTextureId;

    @Inject(method = "generate", at = @At("HEAD"), cancellable = true, require = 0)
    private void glass$notForViews(CallbackInfo ci)
    {
        if(pyramidTextureId != -1 && SpyViewRenderer.INSTANCE.isRendering())
        {
            ci.cancel();
        }
    }
}
