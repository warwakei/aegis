package rich.screens.hud;

/** Closed-form damped spring, preserving velocity when an alert interrupts music. */
final class IslandMotion {
    private double value, velocity;
    IslandMotion(double initial) { value = initial; }

    float advance(double target, double seconds, boolean reduced) {
        if (reduced || seconds > .3 || Math.abs(target-value) < .02 && Math.abs(velocity) < .08) {
            velocity = 0;
            value = target;
        } else {
            double decay = 19, frequency = 16;
            double offset = value - target;
            double phase = (velocity + decay*offset) / frequency;
            double c = Math.cos(frequency*seconds), s = Math.sin(frequency*seconds);
            double damp = Math.exp(-decay*seconds);
            double next = damp * (offset*c + phase*s);
            velocity = damp * frequency * (phase*c - offset*s) - decay*next;
            value = target + next;
        }
        return (float)value;
    }
}
