package rich.modules.impl.combat.aura.attack;

final class SmartTiming {
    private SmartTiming() {}

    static boolean ready(boolean grounded, boolean jumping, double verticalSpeed, double fall) {
        if (grounded) return !jumping && verticalSpeed <= 0;
        return fall > 0 && verticalSpeed < 0;
    }
}
