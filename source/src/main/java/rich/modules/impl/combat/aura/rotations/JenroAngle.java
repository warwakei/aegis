package rich.modules.impl.combat.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import rich.modules.impl.combat.aura.Angle;
import rich.modules.impl.combat.aura.impl.RotateConstructor;

public class JenroAngle extends RotateConstructor {
    private static final double PHI = (1 + Math.sqrt(5)) / 2;

    public JenroAngle() { super("Jenro"); }

    @Override
    public Angle limitAngleChange(Angle current, Angle target, Vec3d point, Entity entity) {
        float yaw = MathHelper.wrapDegrees(target.getYaw() - current.getYaw());
        float pitch = MathHelper.clamp(target.getPitch(), -90, 90) - current.getPitch();
        double distance = Math.hypot(yaw, pitch);
        double response = 1 / (1 + Math.exp(-Math.PI * (distance / 45 - 1)));
        double budget = 32 + 45 * PHI * response;
        double scale = distance <= budget ? 1 : budget / distance;
        return new Angle((float) (current.getYaw() + yaw * scale),
                MathHelper.clamp((float) (current.getPitch() + pitch * scale), -90, 90));
    }

    @Override public Vec3d randomValue() { return Vec3d.ZERO; }
}
