package rich.modules.impl.movement;

import net.minecraft.entity.effect.StatusEffects;
import rich.events.api.EventHandler;
import rich.events.impl.TickEvent;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.BooleanSetting;
import rich.util.Instance;

public class AutoSprint extends ModuleStructure {
    public static AutoSprint getInstance() {
        return Instance.get(AutoSprint.class);
    }

    private final BooleanSetting using = new BooleanSetting("При использовании", "Продолжать при использовании предмета").setValue(false);
    private final BooleanSetting water = new BooleanSetting("В воде", "Разрешать подводный спринт").setValue(true);
    private final BooleanSetting airborne = new BooleanSetting("В воздухе", "Возобновлять спринт в прыжке").setValue(true);

    public AutoSprint() {
        super("AutoSprint", "Автоматический спринт вперёд", ModuleCategory.MOVEMENT);
        settings(using, water, airborne);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        var p = mc.player;
        if (p == null || !p.isAlive() || p.isSpectator() || p.hasVehicle() || p.isGliding()
                || p.isSprinting() || p.isSleeping() || p.hasStatusEffect(StatusEffects.BLINDNESS)) return;
        if (p.isUsingItem() && !using.isValue()) return;
        if (p.horizontalCollision && !p.collidedSoftly || p.isSneaking() && !p.isSwimming()) return;
        if (p.getHungerManager().getFoodLevel() <= 6 && !p.getAbilities().allowFlying) return;
        if (p.isTouchingWater()) {
            if (!water.isValue() || !p.isSubmergedInWater()) return;
        } else if (!airborne.isValue() && !p.isOnGround()) return;
        if (p.forwardSpeed > 0 && p.input.playerInput.forward() && !p.input.playerInput.backward()) {
            p.setSprinting(true);
        }
    }
}
