package rich.modules.impl.misc;

import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextVisitFactory;
import net.minecraft.util.Formatting;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

public class JenroDonText extends ModuleStructure {
    private static final String BIG_SHOT = "больш(?:ая|ой|ую|ою|ие|их|им|ими)\\h+шишк(?:а|и|е|у|ой|ою|ам|ами|ах)|больших\\h+шишек";
    private static final Rank BIG_SHOT_RANK = rank(BIG_SHOT, "БОЛЬШАЯ ШИШКА", Formatting.GOLD, Formatting.LIGHT_PURPLE);
    private static final Rank LORD = rank("госп(?:од(?:ь|я|ю|ем|е)|а)?", "ГОСПОДЬ", Formatting.GREEN, Formatting.AQUA);
    private static final Rank SPONSOR = rank("сп|спонсор(?:а|у|ом|е|к(?:а|и|у|е|ой|ою))?", "СПОНСОР", Formatting.AQUA, Formatting.LIGHT_PURPLE);
    private static final Rank PLAYER = rank("игрок(?:а|у|ом|е|и|ов|ам|ами|ах)?", "Игрок", Formatting.DARK_GRAY, Formatting.GOLD);

    private static final List<Rank> RANKS = List.of(
            BIG_SHOT_RANK,
            rank("вип(?:к(?:а|и|у|е|ой|ою)|а|у|ом|е)?", "Вип", Formatting.DARK_GREEN, Formatting.GREEN),
            rank("премиум(?:а|у|ом|е)?|премк(?:а|и|у|е|ой|ою)", "Премиум", Formatting.DARK_AQUA, Formatting.AQUA),
            rank("креатив(?:а|у|ом|е)?", "Креатив", Formatting.GREEN, Formatting.DARK_GREEN),
            rank("админ(?:а|у|ом|е)?|адм", "Админ", Formatting.LIGHT_PURPLE, Formatting.DARK_PURPLE),
            rank("лорд(?:а|у|ом|е)?", "Лорд", Formatting.GOLD, Formatting.YELLOW),
            rank("создател(?:ь|я|ю|ем|е)|созд", "Создатель", Formatting.YELLOW, Formatting.GOLD),
            rank("основател(?:ь|я|ю|ем|е)", "Основатель", Formatting.DARK_PURPLE, Formatting.LIGHT_PURPLE),
            rank("владелец|владельц(?:а|у|ем|е)", "Владелец", Formatting.DARK_RED, Formatting.RED),
            rank("цезар(?:ь|я|ю|ем|е)", "Цезарь", Formatting.DARK_GREEN, Formatting.DARK_RED),
            rank("президент(?:а|у|ом|е)?|през(?:а|у|ом|е)?", "ПРЕЗИДЕНТ", Formatting.GOLD, Formatting.AQUA),
            rank("бог(?:а|у|ом|е)?", "БОГ", Formatting.DARK_PURPLE, Formatting.YELLOW),
            rank("властелин(?:а|у|ом|е)?|власт(?:а|у|ом|е)?", "ВЛАСТЕЛИН", Formatting.YELLOW, Formatting.GREEN),
            rank("правител(?:ь|я|ю|ем|е)|правик(?:а|у|ом|е)?", "ПРАВИТЕЛЬ", Formatting.AQUA, Formatting.GOLD),
            new Rank("барон(?:а|у|ом|е)?|барик(?:а|у|ом|е)?", "БАРОН", Formatting.YELLOW, Formatting.DARK_RED, "❮", "❯"),
            new Rank("владык(?:а|и|у|е|ой|ою)", "ВЛАДЫКА", Formatting.DARK_RED, Formatting.DARK_GREEN, "❮", "❯"),
            new Rank("султ|султан(?:а|у|ом|е)?", "СУЛТАН", Formatting.DARK_AQUA, Formatting.YELLOW, "❮", "❯"),
            new Rank("мажор(?:а|у|ом|е)?", "МАЖОР", Formatting.GOLD, Formatting.DARK_PURPLE, "❮", "❯"),
            new Rank("хоз|хозяин|хозя(?:ина|ину|ином|ине|ева|ев|евам|евами|евах)", "ХОЗЯИН", Formatting.RED, Formatting.YELLOW, "❮", "❯"),
            LORD, SPONSOR, PLAYER
    );
    private static final String WORD_CHAR = "[\\p{L}\\p{M}\\p{N}_]";
    private static final Pattern WORD = Pattern.compile(
            "(?<!" + WORD_CHAR + ")(?:(?:" + BIG_SHOT + ")|" + WORD_CHAR + "+)(?!" + WORD_CHAR + ")",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public JenroDonText() {
        super("Jenro DonText", "Оформляет названия донатов в локальном чате", ModuleCategory.JENRO);
    }

    public Text decorate(Text message) {
        StringBuilder plain = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        TextVisitFactory.visitFormatted(message, Style.EMPTY, (index, style, codePoint) -> {
            plain.appendCodePoint(codePoint);
            for (int i = 0; i < Character.charCount(codePoint); i++) styles.add(style);
            return true;
        });

        MutableText result = Text.empty();
        int copied = 0;
        var words = WORD.matcher(plain);
        while (words.find()) {
            Rank rank = matchingRank(words.toMatchResult());
            if (rank == null || RankFrame.wraps(plain, words.start(), words.end())) continue;
            appendOriginal(result, plain, styles, copied, words.start());
            Style base = styles.get(words.start()).withBold(rank != PLAYER);
            if (rank == BIG_SHOT_RANK) {
                Style frame = base.withUnderline(false);
                result.append(Text.literal("[").setStyle(frame.withColor(Formatting.YELLOW)));
                result.append(Text.literal(">").setStyle(frame.withColor(Formatting.GOLD)));
                result.append(Text.literal(rank.label()).setStyle(base.withColor(Formatting.LIGHT_PURPLE).withUnderline(true)));
                result.append(Text.literal("<").setStyle(frame.withColor(Formatting.GOLD)));
                result.append(Text.literal("]").setStyle(frame.withColor(Formatting.DARK_AQUA)));
            } else if (rank == LORD || rank == SPONSOR) {
                String leftSymbol = rank == LORD ? "$" : "☛";
                String rightSymbol = rank == LORD ? "$" : "☚";
                result.append(Text.literal("❮").setStyle(base.withColor(rank.edge())));
                result.append(Text.literal(leftSymbol).setStyle(base.withColor(Formatting.YELLOW)));
                result.append(Text.literal(rank.label()).setStyle(base.withColor(rank.center())));
                result.append(Text.literal(rightSymbol).setStyle(base.withColor(Formatting.YELLOW)));
                result.append(Text.literal("❯").setStyle(base.withColor(rank.edge())));
            } else {
                result.append(Text.literal(rank.left()).setStyle(base.withColor(rank.edge())));
                result.append(Text.literal(rank.label()).setStyle(base.withColor(rank.center())));
                result.append(Text.literal(rank.right()).setStyle(base.withColor(rank.edge())));
            }
            copied = words.end();
        }
        if (copied == 0) return message;
        appendOriginal(result, plain, styles, copied, plain.length());
        return result;
    }

    private static void appendOriginal(MutableText result, StringBuilder plain, List<Style> styles, int from, int to) {
        while (from < to) {
            Style style = styles.get(from);
            int next = from + 1;
            while (next < to && style.equals(styles.get(next))) next++;
            result.append(Text.literal(plain.substring(from, next)).setStyle(style));
            from = next;
        }
    }

    private static Rank matchingRank(MatchResult word) {
        for (Rank rank : RANKS) if (rank.pattern().matcher(word.group()).matches()) return rank;
        return null;
    }

    private static Rank rank(String pattern, String label, Formatting edge, Formatting center) {
        return new Rank(pattern, label, edge, center, "[", "]");
    }

    private record Rank(Pattern pattern, String label, Formatting edge, Formatting center, String left, String right) {
        Rank(String pattern, String label, Formatting edge, Formatting center, String left, String right) {
            this(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), label, edge, center, left, right);
        }
    }
}
