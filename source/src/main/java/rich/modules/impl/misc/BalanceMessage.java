package rich.modules.impl.misc;

import java.util.regex.Pattern;

final class BalanceMessage {
    private static final Pattern BALANCE = Pattern.compile(
            "^(?:[»➜⚡✔$•|>\\s]|\\[[^\\]\\r\\n]{1,20}\\]\\s*)*Ваш баланс:\\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)\\s*\\$[.!]?$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static long parse(String line) {
        if (line.length() > 160) return 0;
        var match = BALANCE.matcher(line.strip());
        if (!match.matches()) return 0;
        try { return Long.parseLong(match.group(1).replace(",", "")); }
        catch (NumberFormatException ignored) { return 0; }
    }

}
