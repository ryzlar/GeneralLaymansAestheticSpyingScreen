package ryzlar.glass.client.mixin;

import com.zurrtum.create.client.flywheel.impl.visualization.VisualManagerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ryzlar.glass.client.CreateCompat;

/** What a cloak hides does not go on Flywheel's list (in Create Fly), like a machine put down in it: see CreateCompat. */
@Mixin(value = VisualManagerImpl.class, remap = false)
public abstract class FlywheelVisualsMixin
{
    @Inject(method = "queueAdd", at = @At("HEAD"), cancellable = true, require = 0)
    private void glass$hiddenByCloak(Object object, CallbackInfo ci)
    {
        if(CreateCompat.holdBack(object))
        {
            ci.cancel();
        }
    }
}
