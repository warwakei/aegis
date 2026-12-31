package rich.command.impl;

import java.util.*;
import java.util.stream.Stream;
import rich.command.Command;
import rich.command.SetOptions;
import rich.modules.module.ModuleStructure;
import rich.modules.module.setting.Setting;
import rich.modules.module.setting.implement.*;

public final class InspectCommand extends Command {
    public InspectCommand() {
        super("inspect", "Состояние, бинд и значения настроек модуля", "get");
    }

    @Override public List<String> getLongDesc() {
        return List.of("inspect <модуль> [фильтр] [страница]", "Имена можно писать слитно. Пример: inspect Hud scale",
                "Текстовые поля скрыты. Для изменения: set option <модуль> <ключ> <значение>",
                "Множественный выбор — +пункт для добавления, -пункт для удаления. Варианты по Tab.");
    }

    private record Entry(String key, Setting field) {
        String value() {
            return switch (field) {
                case BooleanSetting b -> b.isValue() ? "on" : "off";
                case SliderSettings s -> (s.isInteger() ? Integer.toString(s.getInt()) : Float.toString(s.getValue()))
                        + " [" + s.getMin() + " … " + s.getMax() + "]";
                case SelectSetting s -> s.getSelected();
                case MultiSelectSetting s -> String.join(", ", s.getSelected());
                case ColorSetting s -> String.format("#%08X", s.getColor());
                case BindSetting s -> Integer.toString(s.getKey());
                case TextSetting s -> "скрыто";
                default -> "—";
            };
        }

        Stream<String> choices() {
            if (field instanceof BooleanSetting) return Stream.of("on","off","toggle");
            if (field instanceof SelectSetting s) return s.getList().stream().map(SetOptions::key);
            if (field instanceof MultiSelectSetting s) return s.getList().stream()
                    .flatMap(v -> Stream.of("+" + SetOptions.key(v), "-" + SetOptions.key(v)));
            if (field instanceof SliderSettings s) return Stream.of(s.isInteger() ?
                    Integer.toString(s.getInt()) : Float.toString(s.getValue()));
            return Stream.empty();
        }

        void set(String raw) {
            String key = SetOptions.key(raw);
            if (field instanceof BooleanSetting b) {
                Boolean value = SetOptions.state(raw);
                if (raw.equalsIgnoreCase("toggle")) value = !b.isValue();
                if (value == null) throw new IllegalArgumentException("Ожидается on, off или toggle");
                b.setValue(value);
            } else if (field instanceof SliderSettings s) {
                double n;
                try { n = Double.parseDouble(raw.replace(',', '.')); }
                catch (NumberFormatException ignored) { n = Double.NaN; }
                if (!Double.isFinite(n) || n < Double.parseDouble(Float.toString(s.getMin()))
                        || n > Double.parseDouble(Float.toString(s.getMax())) || s.isInteger() && n != Math.rint(n))
                    throw new IllegalArgumentException((s.isInteger() ? "Целое число" : "Число")
                            + " от " + s.getMin() + " до " + s.getMax());
                s.setValue((float)n);
            } else if (field instanceof MultiSelectSetting s) {
                if (raw.length() < 2 || !(raw.startsWith("+") || raw.startsWith("-")))
                    throw new IllegalArgumentException("Укажи +пункт или -пункт. Варианты по Tab");
                String item = SetOptions.key(raw.substring(1));
                var matches = s.getList().stream().filter(v -> SetOptions.key(v).equals(item)).toList();
                if (matches.size() != 1) throw new IllegalArgumentException("Варианты: " + String.join(", ", s.getList()));
                String value = matches.getFirst();
                var next = new ArrayList<>(s.getSelected());
                if (raw.startsWith("-")) next.removeIf(value::equals);
                else if (!next.contains(value)) next.add(value);
                s.setSelected(next);
            } else if (field instanceof SelectSetting s) {
                var options = s.getList().stream().filter(v -> SetOptions.key(v).equals(key)).toList();
                if (options.size()!=1) throw new IllegalArgumentException("Варианты: " + String.join(", ", s.getList()));
                s.selected(options.getFirst());
            } else throw new IllegalArgumentException("Это поле доступно только для просмотра");
        }
    }

    private static void collect(List<Entry> rows, List<Setting> settings, String prefix) {
        for (Setting s : settings) {
            String key = prefix + SetOptions.key(s.getName());
            if (s instanceof GroupSetting group) collect(rows, group.getSubSettings(), key + ".");
            else if (!(s instanceof ButtonSetting)) rows.add(new Entry(key, s));
        }
    }

    private static List<Entry> entries(ModuleStructure m) {
        List<Entry> rows = new ArrayList<>();
        collect(rows, m.settings(), "");
        rows.add(new Entry("hidefromkeybinds", m.getHideFromKeybinds()));
        return rows;
    }

    static Stream<String> options(String name, String field) {
        var module = ModulesCommand.find(name);
        if (module == null) return Stream.empty();
        var rows = entries(module).stream();
        if (field == null) return rows.filter(e -> e.field instanceof BooleanSetting ||
                e.field instanceof SliderSettings || e.field instanceof SelectSetting ||
                e.field instanceof MultiSelectSetting).map(Entry::key).distinct();
        return rows.filter(e -> e.key.equals(SetOptions.key(field))).flatMap(Entry::choices);
    }

    static String change(String[] args) {
        if (args.length < 3) return "set option <модуль> <ключ> [значение] · ключи см. inspect";
        var m = ModulesCommand.find(args[1]);
        if (m == null) return ModulesCommand.missing(args[1]);
        var rows = entries(m).stream().filter(e -> e.key.equals(SetOptions.key(args[2]))).toList();
        if (rows.size()!=1) return "Нет однозначного ключа. См. inspect " + args[1];
        var row = rows.getFirst();
        String label = m.getName() + "." + row.key + " = ";
        String before = row.value();
        if (args.length == 3) return label + before;
        try { row.set(String.join(" ", Arrays.copyOfRange(args, 3, args.length))); }
        catch (IllegalArgumentException ex) { return ex.getMessage() + " · " + label + before; }
        return label + before + " → " + row.value();
    }

    @Override public void execute(String label, String[] args) {
        if (args.length == 0) { logDirect(getLongDesc().getFirst()); return; }
        var m = ModulesCommand.find(args[0]);
        if (m == null) { logDirect(ModulesCommand.missing(args[0])); return; }
        int end = args.length;
        int page = end>1 && args[end-1].matches("[0-9]+") ? ModulesCommand.page(args[--end]) : 1;
        String filter = SetOptions.key(String.join("", Arrays.copyOfRange(args, 1, end)));
        ModulesCommand.list(ModulesCommand.summary(m), entries(m).stream().filter(e -> e.key.contains(filter))
                .map(e -> e.key + " = " + e.value()).toList(), page);
    }

    @Override public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) return ModulesCommand.names().filter(n -> SetOptions.key(n).startsWith(SetOptions.key(args[0])));
        if (args.length != 2) return Stream.empty();
        var m = ModulesCommand.find(args[0]);
        return m == null ? Stream.empty() : entries(m).stream().map(Entry::key).filter(k -> k.startsWith(SetOptions.key(args[1])));
    }
}
