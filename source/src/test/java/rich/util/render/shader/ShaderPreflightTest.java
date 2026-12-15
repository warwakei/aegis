package rich.util.render.shader;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShaderPreflightTest {
    @Test public void detectsInterfaceBreaksAndIgnoresComments() {
        var v = ShaderPreflight.inspect("v", "out vec2 uv;\nuniform Data { vec4 color; };\nvoid main(){}");
        var f = ShaderPreflight.inspect("f", "in vec3 uv;\nuniform Data { vec4 opacity; };\n/*void main()*/");
        String diagnostics = v.compare(f);
        assertTrue(diagnostics.contains("Data"));
        assertTrue(diagnostics.contains("uv"));
        assertTrue(diagnostics.contains("missing main"));
        assertTrue(ShaderPreflight.inspect("absent", null).warning().contains("absent"));
    }

    @Test public void bundledShadersAgreeAcrossStages() throws Exception {
        Path dir = Path.of("src/main/resources/assets/rich/shaders/core");
        try (var fragments = Files.newDirectoryStream(dir, "*.fsh")) {
            int checked = 0;
            for (Path path : fragments) {
                String name = path.getFileName().toString().replace(".fsh", "");
                String vertex = name.startsWith("gui_glass") ? "blur" : name.replace("_fragment", "_vertex");
                var v = ShaderPreflight.inspect(vertex, Files.readString(dir.resolve(vertex + ".vsh")));
                var f = ShaderPreflight.inspect(name, Files.readString(path));
                assertEquals(name, "", v.compare(f));
                checked++;
            }
            assertTrue(checked >= 15);
        }
    }
}
