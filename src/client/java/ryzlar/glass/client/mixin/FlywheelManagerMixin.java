package ryzlar.glass.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.zurrtum.create.client.flywheel.impl.visual.DistanceUpdateLimiterImpl;
import com.zurrtum.create.client.flywheel.impl.visualization.VisualizationManagerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ryzlar.glass.client.CreateCompat;
import ryzlar.glass.client.render.SpyViewRenderer;

/** Flywheel (in Create Fly): whether it draws something, and how often it moves it on. */
@Mixin(value = VisualizationManagerImpl.class, remap = false)
public abstract class FlywheelManagerMixin
{
    /**
     * A holo cube's stand-ins are never on Flywheel's list, so Create's normal renderers draw them, which they only do
     * where Flywheel does not (the press and gearbox had black holes where their moving parts are).
     */
    @Inject(method = "supportsVisualization", at = @At("HEAD"), cancellable = true, require = 0)
    private static void glass$notForStandIns(CallbackInfoReturnable<Boolean> cir)
    {
        if(CreateCompat.isDrawingStandIns())
        {
            cir.setReturnValue(false);
        }
    }

    /**
     * Machines further away are moved on only every so many frames. A view is not a frame of its own: with one view the
     * world would only get the odd ones, and a machine moved on every second frame would stand still.
     */
    @WrapWithCondition(method = "beginFrame", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/client/flywheel/impl/visual/DistanceUpdateLimiterImpl;tick()V"))
    private boolean glass$viewsAreNotFrames(DistanceUpdateLimiterImpl limiter)
    {
        return !SpyViewRenderer.INSTANCE.isRendering();
    }
}
