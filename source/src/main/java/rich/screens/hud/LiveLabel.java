package rich.screens.hud;

import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

final class LiveLabel {
    private static final Pattern CLUSTER = Pattern.compile("\\X");

    static String fit(String text, float width, ToDoubleFunction<String> measure) {
        if (text == null || width <= 0) return "";
        if (measure.applyAsDouble(text) <= width) return text;
        if (measure.applyAsDouble("...") > width) return "";
        var matcher = CLUSTER.matcher(text);
        int[] ends = new int[Math.min(256,text.length())+1];
        int n = 0;
        while (n+1 < ends.length && matcher.find()) ends[++n] = matcher.end();
        int left = 0;
        while (left<n) {
            int mid = (left+n+1)>>>1;
            if (measure.applyAsDouble(text.substring(0,ends[mid])+"...")<=width) left=mid;
            else n=mid-1;
        }
        return text.substring(0,ends[left])+"...";
    }
}
