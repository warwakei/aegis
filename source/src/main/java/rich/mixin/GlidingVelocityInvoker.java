package rich.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface GlidingVelocityInvoker {
    @Invoker("calcGlidingVelocity")
    Vec3d aegis$glide(Vec3d velocity);
}
