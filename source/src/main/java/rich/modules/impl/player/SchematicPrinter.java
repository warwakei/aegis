package rich.modules.impl.player;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.slf4j.LoggerFactory;
import rich.events.api.EventHandler;
import rich.events.api.types.Priority;
import rich.events.impl.GameLeftEvent;
import rich.modules.impl.combat.aura.AngleConnection;
import rich.modules.impl.combat.aura.AngleConfig;
import rich.modules.impl.combat.aura.MathAngle;
import rich.modules.impl.combat.aura.rotations.MatrixAngle;
import rich.util.math.TaskPriority;
import rich.events.impl.TickEvent;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.BooleanSetting;
import rich.modules.module.setting.implement.SliderSettings;
import rich.util.inventory.InventoryUtils;
import rich.util.string.chat.ChatMessage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

public final class SchematicPrinter extends ModuleStructure {
    private static final ClassValue<Boolean> INTERACTIVE = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            // Signatures survive remapping, unlike the names of vanilla's block-use methods.
            for (Class<?> current = type; current != null && current != AbstractBlock.class; current = current.getSuperclass()) {
                for (var method : current.getDeclaredMethods()) {
                    Class<?>[] parameters = method.getParameterTypes();
                    if (ActionResult.class.isAssignableFrom(method.getReturnType()) && parameters.length > 0
                            && parameters[parameters.length - 1] == BlockHitResult.class) return true;
                }
            }
            return false;
        }
    };

    private final SliderSettings delay = new SliderSettings("Задержка", "Пауза между установками в тиках").range(5, 20).setValue(5);
    private final AngleConfig rotationConfig = new AngleConfig(new MatrixAngle(), false, false);
    private final Map<BlockPos, Integer> retryAfter = new HashMap<>();
    private LitematicaBridge bridge;
    private ClientWorld world;
    private int tick;
    private int nextScan;
    private int chunkX = Integer.MIN_VALUE, chunkZ = Integer.MIN_VALUE;
    private int scanY;
    private boolean chunkScanReady;
    private final Set<Item> chunkMaterials = new LinkedHashSet<>();
    private final Set<Item> scanMaterials = new LinkedHashSet<>();

    private record Material(Hand hand, int slot, ItemStack stack, boolean creative) {}
    private record Target(BlockPos pos, BlockState state, Material material) {}

    public SchematicPrinter() {
        super("SchematicPrinter", "Ставит блоки видимой схемы Litematica из хотбара, второй руки или креатива", ModuleCategory.PLAYER);
        settings(delay);
    }

    @Override public void deactivate() { clear(); }

    @EventHandler public void onLeave(GameLeftEvent event) { clear(); }

    private void clear() {
        retryAfter.clear();
        world = null;
        tick = 0;
        nextScan = 0;
        chunkX = Integer.MIN_VALUE;
        chunkZ = Integer.MIN_VALUE;
        chunkMaterials.clear();
        scanMaterials.clear();
        chunkScanReady = false;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            clear();
            return;
        }
        if (world != mc.world) {
            clear();
            world = mc.world;
        }
        if (mc.currentScreen != null || mc.player.currentScreenHandler != mc.player.playerScreenHandler
                || mc.player.isSpectator() || mc.player.isUsingItem() || mc.options.useKey.isPressed()
                || mc.options.attackKey.isPressed()) {
                return;
        }

        if (!FabricLoader.getInstance().isModLoaded("litematica")) {
            ChatMessage.brandmessage("SchematicPrinter: нужна Litematica для Minecraft 1.21.11");
            setState(false);
            return;
        }
        try {
            if (bridge == null) bridge = new LitematicaBridge();
            var schematic = bridge.visibleWorld();
            if (schematic == null) {
                        return;
            }
            var layer = bridge.currentLayer();
            scanChunk(schematic, layer);
            if (mc.player.isCreative() && chunkScanReady) stockHotbar();
            if (++tick < nextScan) return;
            nextScan = tick + delay.getInt();
            retryAfter.values().removeIf(until -> until <= tick);
            placeOrApproach(schematic, layer);
        } catch (ReflectiveOperationException | LinkageError e) {
            ChatMessage.brandmessage("SchematicPrinter: эта версия Litematica несовместима");
            LoggerFactory.getLogger(SchematicPrinter.class).warn("Cannot read Litematica schematic", e);
            bridge = null;
            setState(false);
        }
    }

    private void scanChunk(net.minecraft.world.World schematic, LitematicaBridge.Layer layer) throws ReflectiveOperationException {
        int x = mc.player.getBlockPos().getX() >> 4;
        int z = mc.player.getBlockPos().getZ() >> 4;
        if (x != chunkX || z != chunkZ) {
            chunkX = x;
            chunkZ = z;
            scanY = world.getBottomY();
            chunkMaterials.clear();
            scanMaterials.clear();
            chunkScanReady = false;
        }
        BlockPos chunkOrigin = new BlockPos(x << 4, world.getBottomY(), z << 4);
        if (!world.isChunkLoaded(chunkOrigin) || !schematic.isChunkLoaded(chunkOrigin)) return;
        int top = world.getTopYInclusive();
        for (int slice = 0; slice < 8 && scanY <= top; slice++, scanY++) {
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                BlockPos pos = new BlockPos((x << 4) + dx, scanY, (z << 4) + dz);
                BlockState state = schematic.getBlockState(pos);
                if (!state.isAir() && !state.hasBlockEntity() && !state.contains(Properties.DOUBLE_BLOCK_HALF)
                        && !state.contains(Properties.BED_PART) && world.getBlockState(pos).isAir()
                        && layer.includes(pos) && state.getBlock().asItem() instanceof BlockItem) {
                    scanMaterials.add(state.getBlock().asItem());
                }
            }
        }
        if (scanY > top) {
            chunkMaterials.clear();
            chunkMaterials.addAll(scanMaterials);
            chunkScanReady = true;
            scanMaterials.clear();
            scanY = world.getBottomY();
        }
    }

    private void stockHotbar() {
        var inventory = mc.player.getInventory();
        Set<Item> present = new LinkedHashSet<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && chunkMaterials.contains(stack.getItem())) present.add(stack.getItem());
        }
        Item missing = null;
        for (Item item : chunkMaterials) {
            if (!present.contains(item)) { missing = item; break; }
        }
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && chunkMaterials.contains(stack.getItem())) continue;
            if (stack.isEmpty() && missing == null) continue;
            for (var slot : mc.player.playerScreenHandler.slots) {
                if (slot.inventory == inventory && slot.getIndex() == i) {
                    mc.interactionManager.clickCreativeStack(missing == null ? ItemStack.EMPTY : new ItemStack(missing), slot.id);
                    return;
                }
            }
        }
    }

    private void placeOrApproach(net.minecraft.world.World schematic, LitematicaBridge.Layer layer) throws ReflectiveOperationException {
        boolean creative = mc.player.isCreative();
        Map<Item, Material> materials = availableMaterials();
        if (materials.isEmpty() && !creative) return;
        double reach = Math.min(3.0, mc.player.getBlockInteractionRange());
        Vec3d eye = mc.player.getEyePos();
        BlockPos center = mc.player.getBlockPos();
        int scan = (int) Math.ceil(reach) + 1;
        int vertical = Math.min(6, (int) Math.ceil(reach) + 1);
        var targets = new ArrayList<Target>();
        for (BlockPos pos : BlockPos.iterate(center.add(-scan, -vertical, -scan), center.add(scan, vertical, scan))) {
            if (!world.isChunkLoaded(pos) || !schematic.isChunkLoaded(pos) || retryAfter.containsKey(pos)) continue;
            BlockState expected = schematic.getBlockState(pos);
            if (expected.isAir() || expected.hasBlockEntity() || expected.contains(Properties.DOUBLE_BLOCK_HALF)
                    || expected.contains(Properties.BED_PART)) continue;
            Material material = materials.get(expected.getBlock().asItem());
            if (material == null && creative) material = creativeMaterial(expected);
            if (material == null || ((BlockItem) material.stack().getItem()).getBlock() != expected.getBlock()
                    || !world.getBlockState(pos).isAir() || !world.getWorldBorder().contains(pos) || !layer.includes(pos)) continue;
            if (expected.getBlock() instanceof FallingBlock && FallingBlock.canFallThrough(world.getBlockState(pos.down()))) continue;
            targets.add(new Target(pos.toImmutable(), expected, material));
        }
        targets.sort(Comparator.comparingDouble(target -> Vec3d.ofCenter(target.pos()).squaredDistanceTo(eye)));
        for (Target target : targets) {
            if (Vec3d.ofCenter(target.pos()).squaredDistanceTo(eye) > (reach + 1) * (reach + 1)) break;
            var hit = findHit(target, eye, reach);
            if (hit == null) continue;
            var aim = MathAngle.calculateAngle(hit.getPos());
            AngleConnection.INSTANCE.rotateTo(aim, rotationConfig, TaskPriority.STANDARD, this);
            if (AngleConnection.computeRotationDifference(AngleConnection.INSTANCE.getRotation(), aim) > 12.0) {
                nextScan = tick + 1;
                return;
            }
            retryAfter.put(target.pos(), tick + 20);
            place(target.material(), hit);
            return;
        }
    }

    private Map<Item, Material> availableMaterials() {
        Map<Item, Material> materials = new HashMap<>();
        var inventory = mc.player.getInventory();
        int selected = inventory.getSelectedSlot();
        addMaterial(materials, Hand.MAIN_HAND, selected, inventory.getStack(selected));
        addMaterial(materials, Hand.OFF_HAND, -1, mc.player.getOffHandStack());
        for (int slot = 0; slot < 9; slot++) addMaterial(materials, Hand.MAIN_HAND, slot, inventory.getStack(slot));
        return materials;
    }

    private static void addMaterial(Map<Item, Material> materials, Hand hand, int slot, ItemStack stack) {
        if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) materials.putIfAbsent(stack.getItem(), new Material(hand, slot, stack, false));
    }

    /** In creative the block doesn't have to be in the hotbar - it is taken straight from the creative inventory. */
    private static Material creativeMaterial(BlockState expected) {
        Item item = expected.getBlock().asItem();
        if (!(item instanceof BlockItem blockItem) || blockItem.getBlock() != expected.getBlock()) return null;
        return new Material(Hand.MAIN_HAND, -1, new ItemStack(item), true);
    }

    private BlockHitResult findHit(Target target, Vec3d eye, double reach) {
        if (!target.state().canPlaceAt(world, target.pos()) || !world.canPlace(target.state(), target.pos(), ShapeContext.of(mc.player))) return null;
        for (Direction side : Direction.values()) {
            BlockPos support = target.pos().offset(side.getOpposite());
            var anchor = world.getBlockState(support);
            if (anchor.isAir() || (!mc.player.isSneaking() && INTERACTIVE.get(anchor.getBlock().getClass()))) continue;
            Vec3d face = Vec3d.ofCenter(support).add(side.getOffsetX() * 0.499, side.getOffsetY() * 0.499, side.getOffsetZ() * 0.499);
            if (eye.squaredDistanceTo(face) > reach * reach) continue;
            var hit = world.raycast(new RaycastContext(eye, face, RaycastContext.ShapeType.OUTLINE,
                    RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(support) || hit.getSide() != side) continue;
            Material material = target.material();
            var context = new ItemPlacementContext(mc.player, material.hand(), material.stack(), hit);
            if (context.getBlockPos().equals(target.pos()) && context.canPlace()
                    && target.state().equals(target.state().getBlock().getPlacementState(context))) return hit;
        }
        return null;
    }

    private void place(Material material, BlockHitResult hit) {
        if (material.creative() && !equipCreative(material.stack())) return;
        int saved = mc.player.getInventory().getSelectedSlot();
        try {
            if (material.slot() >= 0 && material.slot() != saved) InventoryUtils.selectSlot(material.slot());
            var result = mc.interactionManager.interactBlock(mc.player, material.hand(), hit);
            if (result instanceof ActionResult.Success success && success.swingSource() == ActionResult.SwingSource.CLIENT) {
                mc.player.swingHand(material.hand());
            }
        } finally {
            if (material.slot() >= 0 && material.slot() != saved) InventoryUtils.selectSlot(saved);
        }
    }

    /** Puts the stack into the selected hotbar slot as if it was picked from the creative inventory. */
    private boolean equipCreative(ItemStack stack) {
        int hotbarSlot = mc.player.getInventory().getSelectedSlot();
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(stack.getItem())) {
                InventoryUtils.selectSlot(slot);
                return true;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack existing = mc.player.getInventory().getStack(slot);
            if (existing.isEmpty() || !chunkMaterials.contains(existing.getItem())) {
                hotbarSlot = slot;
                break;
            }
        }
        InventoryUtils.selectSlot(hotbarSlot);
        var slots = mc.player.playerScreenHandler.slots;
        for (int id = 0; id < slots.size(); id++) {
            var slot = slots.get(id);
            if (slot.inventory != mc.player.getInventory() || slot.getIndex() != hotbarSlot) continue;
            mc.interactionManager.clickCreativeStack(stack, id);
            return mc.player.getInventory().getStack(hotbarSlot).isOf(stack.getItem());
        }
        return false;
    }

}
