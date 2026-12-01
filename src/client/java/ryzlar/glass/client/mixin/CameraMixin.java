package ryzlar.glass.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ryzlar.glass.client.render.CloakHider;
import ryzlar.glass.client.render.GlassCamera;

/**
 * Lets a terminal camera have any rotation, including roll. Also stops the third person camera with the world as it is
 * drawn, so it does not bump into what a cloak hides.
 */
@Mixin(Camera.class)
public abstract class CameraMixin implements GlassCamera
{
    @Shadow
    private Vec3 position;

    @Shadow
    @Final
    private Quaternionf rotation;

    @Shadow
    @Final
    private Vector3f forwards;

    @Shadow
    @Final
    private Vector3f up;

    @Shadow
    @Final
    private Vector3f left;

    //Not required: a mod with its own third person camera may have replaced this.
    @WrapOperation(method = "getMaxZoom", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/BlockGetter;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult glass$clipAsDrawn(BlockGetter level, ClipContext clip, Operation<BlockHitResult> original)
    {
        //At this point the camera has not been moved back yet: it is still at the eye.
        return original.call(CloakHider.hidesAnything() ? CloakHider.cameraWorld(level, position) : level, clip);
    }

    @Unique
    @Override
    public void glass$setFullRotation(Quaternionf newRotation)
    {
        rotation.set(newRotation);
        newRotation.transform(0F, 0F, -1F, forwards);
        newRotation.transform(0F, 1F, 0F, up);
        newRotation.transform(-1F, 0F, 0F, left);
    }
}
