package rich.screens.hud;

import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

/** A two-line vertical handoff avoids clipping deferred Minecraft glyphs with
 * the immediate UI renderer. Pages end on words or whole grapheme clusters. */
final class IslandTicker {
    private static final Pattern GRAPHEME = Pattern.compile("\\X");
    private static final double PERIOD = 3.2, SLIDE = .34;
    private String text, current = "", outgoing;
    private float width, size;
    private boolean scroll;
    private int next;
    private double age;

    String current() { return current; }
    String outgoing() { return outgoing; }
    float blend() {
        if (outgoing == null) return 1;
        float t = (float)Math.clamp(age/SLIDE,0,1);
        return t*t*(3-2*t);
    }

    void reset() { text = null; }

    void update(String label, float width, float size, boolean scroll, double dt, ToDoubleFunction<String> measure) {
        if (text == null || !text.equals(label) || this.width != width || this.size != size || this.scroll != scroll) {
            text = label;
            this.width = width;
            this.size = size;
            this.scroll = scroll;
            age = 0;
            outgoing = null;
            next = 0;
            if (width <= 0 || text.isBlank()) current = "";
            else if (!scroll) current = LiveLabel.fit(text,width,measure);
            else page(measure);
            return;
        }
        if (!scroll || next == 0 && current.equals(text)) return;
        age += Math.max(0,dt);
        if (age >= PERIOD) {
            age %= PERIOD;
            outgoing = current;
            page(measure);
        }
        if (age >= SLIDE) outgoing = null;
    }

    private void page(ToDoubleFunction<String> measure) {
        int start = next;
        int end = text.length();
        if (measure.applyAsDouble(text.substring(start)) > width) {
            var matcher = GRAPHEME.matcher(text).region(start,end);
            int[] stops = new int[Math.min(256,end-start)+1];
            int n = 0;
            stops[0] = start;
            while (n+1 < stops.length && matcher.find()) stops[++n] = matcher.end();
            int fit = 0;
            while (fit < n) {
                int mid = (fit+n+1) >>> 1;
                if (measure.applyAsDouble(text.substring(start,stops[mid])) <= width) fit = mid;
                else n = mid-1;
            }
            if (fit == 0) {
                current = "";
                next = 0;
                return;
            }
            end = stops[fit];
            if (end < text.length() && !Character.isWhitespace(text.codePointAt(end))) {
                // For an unbroken long word, filling the available line wins.
                for (int i=fit-1; i>0; i--) {
                    if (Character.isWhitespace(text.codePointAt(stops[i]))) {
                        end = stops[i];
                        break;
                    }
                }
            }
        }
        current = text.substring(start,end).stripTrailing();
        while (end < text.length() && Character.isWhitespace(text.codePointAt(end)))
            end += Character.charCount(text.codePointAt(end));
        next = end == text.length() ? 0 : end;
    }
}
