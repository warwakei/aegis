package rich.command.impl;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import rich.command.Command;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

public final class DebugSnapshotCommand extends Command {
    private static final int RADIUS = 8;
    private static final long INTERVAL = TimeUnit.SECONDS.toNanos(1);
    private boolean enabled;
    private long nextSnapshot;

    public DebugSnapshotCommand() {
        super("debugmcp", "Локальный снимок мира для MCP. debugmcp on/off");
        ClientTickEvents.END_CLIENT_TICK.register(this::snapshot);
    }

    @Override
    public void execute(String label, String[] args) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (args.length == 1 && args[0].equalsIgnoreCase("on")) {
            enabled = true;
            nextSnapshot = 0;
            logDirect("Локальная диагностика включена: " + file(client));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("off")) {
            enabled = false;
            try {
                Files.deleteIfExists(file(client));
                logDirect("Локальная диагностика выключена, снимок удалён.");
            } catch (IOException e) {
                logDirect("Диагностика остановлена. Не удалось удалить снимок: " + e.getMessage());
            }
        } else {
            logDirect("Диагностика " + (enabled ? "включена" : "выключена") + ". Используйте on или off.");
        }
    }

    private void snapshot(MinecraftClient client) {
        long now = System.nanoTime();
        if (!enabled || (nextSnapshot != 0 && now - nextSnapshot < 0)) return;
        nextSnapshot = now + INTERVAL;
        JsonObject snapshot = new JsonObject();
        snapshot.addProperty("capturedAt", System.currentTimeMillis());
        snapshot.addProperty("inWorld", client.world != null && client.player != null);
        if (client.world != null && client.player != null) {
            var player = client.player;
            var world = client.world;
            JsonObject info = new JsonObject();
            info.add("position", numbers(player.getX(), player.getY(), player.getZ()));
            var velocity = player.getVelocity();
            info.add("velocity", numbers(velocity.x, velocity.y, velocity.z));
            info.addProperty("onGround", player.isOnGround());
            snapshot.add("player", info);
            snapshot.addProperty("dimension", world.getRegistryKey().getValue().toString());

            JsonArray entities = new JsonArray();
            for (var entity : world.getOtherEntities(player, player.getBoundingBox().expand(20),
                    e -> !(e instanceof net.minecraft.entity.player.PlayerEntity))) {
                if (entities.size() == 128) break;
                JsonObject item = new JsonObject();
                item.addProperty("id", entity.getId());
                item.addProperty("type", Registries.ENTITY_TYPE.getId(entity.getType()).toString());
                item.add("position", numbers(entity.getX(), entity.getY(), entity.getZ()));
                Box box = entity.getBoundingBox();
                item.add("bounds", numbers(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
                if (entity instanceof DisplayEntity display && display.getRenderState() != null) {
                    var matrix = display.getRenderState().transformation()
                            .interpolate(display.getLerpProgress(1)).getMatrix();
                    item.add("displayTranslation", numbers(matrix.m30(), matrix.m31(), matrix.m32()));
                    item.add("displayTransformColumns", numbers(
                            matrix.m00(), matrix.m01(), matrix.m02(),
                            matrix.m10(), matrix.m11(), matrix.m12(),
                            matrix.m20(), matrix.m21(), matrix.m22()));
                    if (display instanceof DisplayEntity.BlockDisplayEntity block && block.getData() != null) {
                        item.addProperty("displayBlock", Registries.BLOCK.getId(block.getData().blockState().getBlock()).toString());
                    }
                }
                entities.add(item);
            }
            snapshot.add("entities", entities);

            JsonArray blocks = new JsonArray();
            BlockPos center = player.getBlockPos();
            for (BlockPos pos : BlockPos.iterate(center.add(-RADIUS, -4, -RADIUS), center.add(RADIUS, 4, RADIUS))) {
                if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                var state = world.getBlockState(pos);
                if (state.isAir()) continue;
                JsonObject item = new JsonObject();
                item.add("position", numbers(pos.getX(), pos.getY(), pos.getZ()));
                item.addProperty("type", Registries.BLOCK.getId(state.getBlock()).toString());
                item.addProperty("collision", !state.getCollisionShape(world, pos).isEmpty());
                blocks.add(item);
            }
            snapshot.add("blocks", blocks);
        }
        Path target = file(client);
        try {
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling("snapshot.tmp");
            Files.writeString(temp, snapshot.toString());
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            enabled = false;
            logDirect("Диагностика остановлена: " + e.getMessage());
        }
    }

    private static Path file(MinecraftClient client) {
        return client.runDirectory.toPath().resolve("AegisNeo/debug-mcp/snapshot.json").toAbsolutePath();
    }

    private static JsonArray numbers(double... values) {
        JsonArray array = new JsonArray();
        for (double value : values) array.add(value);
        return array;
    }
}
