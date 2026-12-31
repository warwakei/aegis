package rich;

import lombok.Getter;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.lwjgl.glfw.GLFW;
import rich.manager.Manager;

public class Initialization implements ClientModInitializer {

    @Getter
    private static Initialization instance;

    @Getter
    private Manager manager;

    private boolean maximizePending;

    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            var window = client.getWindow();
            if (window.isFullscreen()) {
                window.toggleFullscreen();
                client.options.getFullscreen().setValue(false);
            }
            maximizePending = true;
        });
        // Wait for Minecraft to detach the fullscreen monitor on the next buffer swap.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!maximizePending) return;
            long handle = client.getWindow().getHandle();
            if (handle == 0 || GLFW.glfwGetWindowMonitor(handle) != 0) return;
            maximizePending = false;
            GLFW.glfwMaximizeWindow(handle);
            if (GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_WAYLAND) GLFW.glfwFocusWindow(handle);
        });
    }

    public void init() {
        instance = this;
        manager = new Manager();
        manager.init();
    }
}
