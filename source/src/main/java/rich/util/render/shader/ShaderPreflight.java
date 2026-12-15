package rich.util.render.shader;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Diagnostics for the simple GLSL interfaces used by the UI. Never rejects a
 * pipeline: the driver also sees preprocessor defines and resolved imports. */
record ShaderPreflight(String warning, Map<String, String> inputs,
                       Map<String, String> outputs, Map<String, String> blocks) {
    private static final Pattern COMMENT = Pattern.compile("//[^\\n]*|/\\*[\\s\\S]*?\\*/");
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(");
    private static final Pattern VARYING = Pattern.compile("(?m)^\\h*(?:flat\\h+)?(in|out)\\h+(\\w+)\\h+(\\w+)\\h*;");
    private static final Pattern BLOCK = Pattern.compile("\\buniform\\s+(\\w+)\\s*\\{([^{}]*)}");
    private static final Pattern SPACE = Pattern.compile("\\s+");

    static ShaderPreflight inspect(String id, String source) {
        if (source == null || source.isBlank())
            return new ShaderPreflight(id + " missing; ", Map.of(), Map.of(), Map.of());
        String code = COMMENT.matcher(source).replaceAll(" ");
        String warning = MAIN.matcher(code).find() ? "" : id + " missing main; ";
        if (source.indexOf(0) >= 0) warning += id + " embedded NUL; ";
        Map<String, String> inputs = new HashMap<>(), outputs = new HashMap<>(), blocks = new HashMap<>();
        var varying = VARYING.matcher(code);
        while (varying.find()) {
            var fields = varying.group(1).equals("in") ? inputs : outputs;
            fields.put(varying.group(3), varying.group(2));
        }
        var block = BLOCK.matcher(code);
        while (block.find()) blocks.put(block.group(1), SPACE.matcher(block.group(2)).replaceAll(""));
        return new ShaderPreflight(warning, Map.copyOf(inputs), Map.copyOf(outputs), Map.copyOf(blocks));
    }

    String compare(ShaderPreflight fragment) {
        var result = new StringBuilder(warning).append(fragment.warning);
        fragment.inputs.forEach((name, type) -> {
            if (!type.equals(outputs.get(name)))
                result.append(name).append(" expected ").append(type).append(", vertex supplies ")
                        .append(outputs.getOrDefault(name, "nothing")).append("; ");
        });
        fragment.blocks.forEach((name, members) -> {
            if (blocks.containsKey(name) && !members.equals(blocks.get(name)))
                result.append("uniform block mismatch: ").append(name).append("; ");
        });
        return result.toString();
    }
}
