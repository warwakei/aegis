package rich.screens.hud;

/** Layout units match the inverse pose used by HudManager for input. */
final class IslandPlayback {
    static final int BUTTON_STEP = 30, BUTTON_Y = 65;
    static final int PREVIOUS = 0, PLAY_PAUSE = 1, NEXT = 2;
    private double position;
    private double duration;
    private boolean remaining;

    static int button(double dx, double dy) {
        if (Math.abs(dy - BUTTON_Y) > 12) return -1;
        if (Math.abs(dx) <= 13) return PLAY_PAUSE;
        if (Math.abs(Math.abs(dx)-BUTTON_STEP) <= 12) return dx < 0 ? PREVIOUS : NEXT;
        return -1;
    }

    void update(double seconds, double duration) {
        this.duration = Double.isFinite(duration) && duration > 0 ? duration : 0;
        position = Double.isFinite(seconds) ? Math.max(0,seconds) : 0;
        if (known()) position = Math.min(position,duration);
    }

    boolean known() { return duration > 0; }
    float fraction() { return known() ? (float)(position/duration) : 0; }
    void toggleRemaining() { if (known()) remaining = !remaining; }
    String elapsed() { return stamp(position); }
    String length() {
        if (!known()) return "--:--";
        return remaining ? "-" + stamp(Math.ceil(duration-position)) : stamp(duration);
    }

    private static String stamp(double seconds) {
        int n = (int)seconds;
        return (n>=3600 ? n/3600 + ":" + pair(n/60%60) : String.valueOf(n/60)) + ":" + pair(n%60);
    }

    private static String pair(int n) { return n<10 ? "0"+n : String.valueOf(n); }
}
