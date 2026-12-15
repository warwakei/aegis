package rich.modules.impl.combat;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import rich.events.api.EventHandler;
import rich.events.api.types.EventType;
import rich.events.impl.RotationUpdateEvent;
import rich.modules.impl.combat.aura.Angle;
import rich.modules.impl.combat.aura.AngleConfig;
import rich.modules.impl.combat.aura.AngleConnection;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.BooleanSetting;
import rich.modules.module.setting.implement.MultiSelectSetting;
import rich.modules.module.setting.implement.SelectSetting;
import rich.modules.module.setting.implement.SliderSettings;
import rich.util.Instance;
import rich.util.math.TaskPriority;
import rich.util.repository.friend.FriendUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ProjectileHelper extends ModuleStructure {
    private static final double[] AIM_HEIGHT_OFFSETS = {0, 0.18, -0.18, 0.34, -0.34};

    private final SliderSettings searchDistance = new SliderSettings("Дистанция поиска", "Радиус поиска цели вокруг игрока")
            .range(5F, 96F).setValue(48);
    private final SliderSettings fov = new SliderSettings("FOV", "Угол поиска цели вокруг прицела")
            .setValue(35).range(3F, 110F);
    private final BooleanSetting autoShoot = new BooleanSetting("Авто-выстрел", "Выпускает заряженную стрелу при свободной траектории")
            .setValue(false);
    private final MultiSelectSetting targetType = new MultiSelectSetting("Тип таргета", "Фильтрует цели по типу")
            .value("Players", "Mobs", "Animals", "Armor Stand")
            .selected("Players", "Mobs", "Animals");
    private final SelectSetting priority = new SelectSetting("Приоритет", "Порядок выбора достижимых целей")
            .value("Distance", "Crosshair", "Flight Time");
    private final SliderSettings extraTicks = new SliderSettings("Поправка задержки", "Дополнительные тики движения цели")
            .range(0f, 5f).setValue(0);
    private final BooleanSetting terrain = new BooleanSetting("Рельеф", "Учитывать препятствия и падение цели").setValue(true);
    private final java.util.Map<LivingEntity, TargetHistory> histories = new java.util.WeakHashMap<>();
    private final BooleanSetting pingLead = new BooleanSetting("Задержка сети", "Дополнительное упреждение по пингу, до 4 тиков").setValue(false);
    private final SliderSettings precision = new SliderSettings("Запас точности", "Минимум успешных проб разброса в процентах")
            .range(0, 100).setValue(60).visible(autoShoot::isValue);
    private final SliderSettings horizon = new SliderSettings("Горизонт (тики)", "Предел длительности полёта")
            .range(5, ArrowBallistics.MAX_TICKS).setValue(60);
    private final BooleanSetting glidingPhysics = new BooleanSetting("Физика элитр", "Модель полёта Minecraft с поправкой на ускорение").setValue(true);
    private final BooleanSetting autoTrident = new BooleanSetting("Автобросок", "Отпускать заряженный трезубец").setValue(false).visible(autoShoot::isValue);
    private final BooleanSetting avoidObstruction = new BooleanSetting("Проверять путь", "Учитывать других существ перед целью").setValue(true);
    private final BooleanSetting adaptive = new BooleanSetting("Адаптивное упреждение",
            "Снижать упреждение при остановках и поворотах (39–72%)").setValue(true);
    private LivingEntity currentTarget;
    private ItemStack preparedBow = ItemStack.EMPTY;
    private PlayerEntity preparedPlayer;
    private Hand preparedHand;
    private int preparedSlot;

    private record Aim(LivingEntity target, Angle angle, double ticks) {}

    public ProjectileHelper() {
        super("ProjectileHelper", "Projectile Helper", ModuleCategory.COMBAT);
        settings(searchDistance, fov, autoShoot, targetType, priority, extraTicks, terrain, precision, horizon, glidingPhysics, autoTrident, avoidObstruction, pingLead, adaptive);
    }

    public static ProjectileHelper getInstance() {
        return Instance.get(ProjectileHelper.class);
    }

    public LivingEntity getCurrentTarget() {
        return currentTarget;
    }

    @Override
    public void deactivate() {
        histories.clear();
        currentTarget = null;
        clearPreparation();
    }

    @EventHandler
    public void onRotationUpdate(RotationUpdateEvent event) {
        if (mc.player == null || mc.world == null) {
            currentTarget = null;
            histories.clear();
            clearPreparation();
            return;
        }
        if (event.getType() == EventType.PRE) {
            checkPreparation();
            double radius = searchDistance.getValue() + 8;
            for (PlayerEntity player : mc.world.getPlayers()) {
                if (player != mc.player && mc.player.squaredDistanceTo(player) <= radius * radius) observe(player);
            }
        }

        ItemStack stack = mc.player.isUsingItem() ? mc.player.getActiveItem() : mc.player.getMainHandStack();
        double speed = projectileSpeed(stack);
        if (speed <= 0) {
            currentTarget = null;
            return;
        }
        Vec3d origin = new Vec3d(mc.player.getX(), mc.player.getEyeY() - (double) 0.1f, mc.player.getZ());
        Vec3d movement = mc.player.getMovement();
        Vec3d inherited = ArrowBallistics.inheritance(movement, mc.player.isOnGround(),
                stack.getItem() instanceof CrossbowItem);
        if (event.getType() == EventType.POST) {
            tryAutoShoot(stack, origin, inherited, speed);
            return;
        }
        if (event.getType() != EventType.PRE) return;

        Aim aim = findAim(origin, inherited, speed, stack.getItem() instanceof TridentItem);
        currentTarget = aim == null ? null : aim.target();
        if (aim != null) {
            AngleConnection.INSTANCE.rotateTo(aim.angle(), AngleConfig.DEFAULT, TaskPriority.HIGH_IMPORTANCE_1, this);
        }
    }

    private Aim findAim(Vec3d origin, Vec3d inherited, double speed, boolean trident) {
        List<LivingEntity> candidates = new ArrayList<>();
        double range = searchDistance.getValue();
        for (Entity entity : mc.world.getOtherEntities(mc.player, mc.player.getBoundingBox().expand(range))) {
            if (entity instanceof LivingEntity living && isValidTarget(living)
                    && mc.player.squaredDistanceTo(entity) <= range * range
                    && crosshairDistance(origin, living) <= fov.getValue()) {
                candidates.add(living);
            }
        }
        Comparator<LivingEntity> distance = Comparator.comparingDouble(target -> mc.player.squaredDistanceTo(target));
        if (priority.isSelected("Crosshair")) {
            candidates.sort(Comparator.comparingDouble((LivingEntity target) -> crosshairDistance(origin, target))
                    .thenComparing(distance));
        } else {
            candidates.sort(distance);
        }

        Aim fastest = null;
        for (LivingEntity target : candidates) {
            Vec3d center = target.getBoundingBox().getCenter();
            Vec3d[] path = targetMotion(target);
            for (double heightOffset : AIM_HEIGHT_OFFSETS) {
                Vec3d delta = center.add(0, target.getHeight() * heightOffset, 0).subtract(origin);
                for (ArrowBallistics.Shot solution : ArrowBallistics.solve(delta, inherited, path, speed)) {
                    if (solution.flightTicks() > horizon.getInt()) break;
                    double impact = trace(origin, solution.direction().multiply(speed).add(inherited),
                            target, path, (int) Math.ceil(solution.flightTicks()), trident);
                    if (impact < 0) continue;
                    Aim aim = new Aim(target, angle(solution.direction()), impact);
                    if (!priority.isSelected("Flight Time")) return aim;
                    if (fastest == null || aim.ticks() < fastest.ticks()) fastest = aim;
                }
            }
        }
        return fastest;
    }

    private void tryAutoShoot(ItemStack stack, Vec3d origin, Vec3d inherited, double speed) {
        boolean trident = stack.getItem() instanceof TridentItem;
        if (!autoShoot.isValue() || mc.currentScreen != null || !mc.player.isUsingItem()
                || !(trident ? autoTrident.isValue() : stack.getItem() instanceof BowItem)
                || mc.player.getItemUseTime() < (trident ? 10 : 20) || mc.interactionManager == null
                || currentTarget == null || !isValidTarget(currentTarget)
                || mc.player.squaredDistanceTo(currentTarget) > Math.pow(searchDistance.getValue(), 2)) return;

        // A release packet uses the rotation already sent to the server.
        Angle serverAngle = AngleConnection.INSTANCE.getServerAngle();
        Vec3d direction = Vec3d.fromPolar(serverAngle.getPitch(), serverAngle.getYaw());
        Vec3d[] targetPath = targetMotion(currentTarget);
        double impact = trace(origin, direction.multiply(speed).add(inherited),
                currentTarget, targetPath, horizon.getInt(), trident);
        if (impact < 0 || !hasSpreadMargin(origin, direction, inherited, speed, targetPath, impact, trident)) return;

        int powderSlot = trident ? -1 : findPowder();
        if (powderSlot >= 0 && preparedBow != stack) {
            prepareWithPowder(stack, powderSlot);
            return;
        }
        mc.interactionManager.stopUsingItem(mc.player);
        clearPreparation();
        currentTarget = null;
    }

    private boolean hasSpreadMargin(Vec3d origin, Vec3d direction, Vec3d inherited,
                                    double speed, Vec3d[] targetPath, double impact, boolean trident) {
        // Vanilla adds triangular noise per axis; probe around the mean, without claiming to predict its RNG.
        double probeRadius = 0.0172275 * 0.35;
        Vec3d horizontal = new Vec3d(direction.z, 0, -direction.x);
        if (horizontal.lengthSquared() < 1e-8) horizontal = new Vec3d(1, 0, 0);
        horizontal = horizontal.normalize().multiply(probeRadius);
        Vec3d vertical = direction.crossProduct(horizontal);
        int limit = Math.min(ArrowBallistics.MAX_TICKS, (int) Math.ceil(impact) + 3);
        final int samples = 32;
        int required = (int) Math.ceil(samples * precision.getValue() / 100.0);
        if (required == 0) return true;
        for (int i = 0; i < samples; i++) {
            double phase = i * 2.399963229728653;
            double radius = Math.sqrt(-2 * Math.log(1 - (i + 0.5) / samples)) / (0.35 * Math.sqrt(6));
            Vec3d offset = horizontal.multiply(Math.cos(phase) * radius).add(vertical.multiply(Math.sin(phase) * radius));
            Vec3d launch = direction.add(offset).multiply(speed).add(inherited);
            if (trace(origin, launch, currentTarget, targetPath, limit, trident) >= 0 && --required == 0) return true;
            if (samples - i - 1 < required) return false;
        }
        return false;
    }

    private int findPowder() {
        PlayerInventory inventory = mc.player.getInventory();
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            if (inventory.getStack(slot).isOf(Items.BLAZE_POWDER)) return slot;
        }
        return -1;
    }

    private void prepareWithPowder(ItemStack bow, int powderSlot) {
        var player = mc.player;
        var interaction = mc.interactionManager;
        PlayerInventory inventory = player.getInventory();
        int originalSlot = inventory.getSelectedSlot();
        Hand bowHand = player.getActiveHand();
        boolean switchesSlot = originalSlot != powderSlot;
        if (bowHand == Hand.MAIN_HAND && switchesSlot) player.clearActiveItem();

        // interactItem synchronizes the selected slot before sending the use.
        inventory.setSelectedSlot(powderSlot);
        try {
            interaction.interactItem(player, Hand.MAIN_HAND);
        } finally {
            inventory.setSelectedSlot(originalSlot);
        }
        preparedBow = bow;
        preparedPlayer = player;
        preparedHand = bowHand;
        preparedSlot = originalSlot;
        // Restart on the next normal use tick if the player is still holding the button.
    }

    private void checkPreparation() {
        if (preparedBow.isEmpty()) return;
        var player = mc.player;
        if (preparedPlayer != player || !autoShoot.isValue() || mc.currentScreen != null
                || player.getInventory().getSelectedSlot() != preparedSlot
                || player.getStackInHand(preparedHand) != preparedBow
                || player.isUsingItem() && player.getActiveItem() != preparedBow
                || !player.isUsingItem() && !mc.options.useKey.isPressed()) {
            clearPreparation();
        }
    }

    private void clearPreparation() {
        preparedBow = ItemStack.EMPTY;
        preparedPlayer = null;
        preparedHand = null;
    }

    private double trace(Vec3d position, Vec3d velocity, LivingEntity target, Vec3d[] motion, int ticks, boolean trident) {
        Box targetBounds = target.getBoundingBox();
        for (int tick = 0; tick < Math.min(ticks, motion.length - 1); tick++) {
            // ProjectileUtil#getToleranceMargin, based on the projectile age.
            Box hitbox = targetBounds.expand(Math.clamp((tick - 2) / 20f, 0f, 0.3f));
            Vec3d next = position.add(velocity);
            // Raycast in the frame of the moving target, so each segment uses its own tick.
            Vec3d relativeStart = position.subtract(motion[tick]);
            Vec3d relativeEnd = next.subtract(motion[tick + 1]);
            var hit = hitbox.contains(relativeStart) ? java.util.Optional.of(relativeStart) : hitbox.raycast(relativeStart, relativeEnd);
            var block = mc.world.raycast(new RaycastContext(position, next,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (avoidObstruction.isValue()) {
                Vec3d end = next;
                if (hit.isPresent()) {
                    double length = relativeStart.distanceTo(relativeEnd);
                    if (length > 1e-8) end = position.lerp(next, relativeStart.distanceTo(hit.get()) / length);
                }
                for (Entity other : mc.world.getOtherEntities(mc.player, new Box(position, end).expand(0.3))) {
                    if (other == target || !(other instanceof LivingEntity) || !other.isAlive() || other.isSpectator()) continue;
                    Box body = other.getBoundingBox().expand(0.1);
                    if (body.contains(position) || body.raycast(position, end).isPresent()) return -1;
                }
            }
            if (hit.isPresent()) {
                double segment = relativeStart.distanceTo(relativeEnd);
                double portion = segment < 1e-8 ? 0 : relativeStart.distanceTo(hit.get()) / segment;
                if (block.getType() == HitResult.Type.MISS
                        || position.squaredDistanceTo(block.getPos()) > position.squaredDistanceTo(position.lerp(next, portion))) {
                    return tick + portion;
                }
            }
            if (block.getType() != HitResult.Type.MISS) return -1;

            boolean water = mc.world.getFluidState(BlockPos.ofFloored(position)).isIn(FluidTags.WATER);
            double drag = water && !trident ? (double) 0.6f : ArrowBallistics.DRAG;
            position = next;
            velocity = velocity.multiply(drag).add(0, -ArrowBallistics.GRAVITY, 0);
        }
        return -1;
    }

    private TargetHistory observe(LivingEntity target) {
        Vec3d pos = target.getEntityPos();
        boolean flying = target.isGliding();
        TargetHistory history = histories.computeIfAbsent(target, ignored -> new TargetHistory());
        history.sample(target.age, pos, pos.subtract(target.lastX, target.lastY, target.lastZ), flying);
        return history;
    }

    private Vec3d[] targetMotion(LivingEntity target) {
        TargetHistory history = observe(target);
        Vec3d pos = target.getEntityPos();
        boolean flying = target.isGliding();
        Vec3d v = history.velocity();
        Vec3d a = flying ? history.acceleration() : Vec3d.ZERO;
        Vec3d offset = Vec3d.ZERO;
        if (target.isInterpolating()) {
            Vec3d pending = target.getInterpolator().getLerpedPos().subtract(pos);
            if (pending.lengthSquared() <= 36) offset = pending;
            else v = a = Vec3d.ZERO;
        }
        double lead = extraTicks.getValue();
        if (pingLead.isValue() && mc.getNetworkHandler() != null) {
            var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) lead += Math.clamp(entry.getLatency() / 50.0, 0, 4);
        }
        // The destination of network interpolation is already observed, not future motion.
        // Never damp this offset, the shooter's inherited velocity or arrow gravity.
        boolean crouching = target.isSneaking();
        double reference = flying ? 1.5 : 0.216;
        if (!flying && target instanceof PlayerEntity player) {
            // MOVEMENT_SPEED includes replicated potion and sprint modifiers. Use the
            // steady-state speed on ordinary blocks only as a scale for the filter.
            double attribute = player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.MOVEMENT_SPEED);
            reference = Math.max(0.05, attribute * 0.98 / (1 - 0.546));
            if (crouching) {
                reference *= player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.SNEAKING_SPEED);
                if (target.isOnGround() && v.horizontalLength() > reference) {
                    double ratio = reference / v.horizontalLength();
                    v = v.multiply(ratio, 1, ratio);
                }
            }
        }
        double initial = adaptive.isValue() ? history.lead(1, reference, crouching, target.isSprinting()) : 1;
        offset = offset.add(v.multiply(lead * initial));
        Vec3d[] path = new Vec3d[ArrowBallistics.MAX_TICKS + 1];
        path[0] = offset;
        boolean gravity = !flying && !target.hasNoGravity() && !target.isTouchingWater()
                && !(target instanceof PlayerEntity player && player.getAbilities().flying);
        double fall = target.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GRAVITY);
        if (target.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING) && v.y < 0)
            fall = Math.min(0.01, fall);
        if (target.isOnGround() && v.y < 0) v = v.multiply(1, 0, 1);
        // Infer external acceleration (e.g. fireworks) from measured motion minus
        // vanilla lift/turn/drag. Fade the residual rather than assuming permanent boost.
        var glide = flying && glidingPhysics.isValue() ? (rich.mixin.GlidingVelocityInvoker) target : null;
        if (glide != null) {
            Vec3d previous = v.subtract(a);
            a = v.subtract(glide.aegis$glide(previous));
            if (a.lengthSquared() > 0.12) a = a.normalize().multiply(0.34);
        }
        for (int i = 1; i < path.length; i++) {
            if (glide != null) v = glide.aegis$glide(v);
            v = v.add(a);
            a = a.multiply(0.68);
            if (terrain.isValue()) {
                if (gravity) v = v.add(0, -fall, 0).multiply(1, 0.98f, 1);
            }
            double factor = adaptive.isValue() ? history.lead(i, reference, crouching, target.isSprinting()) : 1;
            // Keep simulation velocity intact. Multiplying it recursively would make
            // every moving player stop exponentially, including a steady glider.
            Vec3d step = v.multiply(factor, flying ? factor : 1, factor);
            if (terrain.isValue()) {
                Vec3d actual = Entity.adjustMovementForCollisions(target, step, target.getBoundingBox().offset(offset),
                        mc.world, List.of());
                v = v.multiply(actual.x == step.x ? 1 : 0, actual.y == step.y ? 1 : 0, actual.z == step.z ? 1 : 0);
                step = actual;
            }
            offset = offset.add(step);
            path[i] = offset;
            if (!flying && v.lengthSquared() < 1e-12 && a.lengthSquared() < 1e-12) {
                java.util.Arrays.fill(path, i + 1, path.length, offset);
                break;
            }
        }
        return path;
    }

    private double projectileSpeed(ItemStack stack) {
        if (stack.getItem() instanceof BowItem && mc.player.isUsingItem()) {
            float pull = BowItem.getPullProgress(mc.player.getItemUseTime());
            return pull < 0.1f ? 0 : 3.0f * pull;
        }
        if (stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack)) {
            var charged = stack.get(DataComponentTypes.CHARGED_PROJECTILES);
            return charged != null && !charged.contains(Items.FIREWORK_ROCKET) ? 3.15f : 0;
        }
        if (stack.getItem() instanceof TridentItem && mc.player.isUsingItem()
                && net.minecraft.enchantment.EnchantmentHelper.getTridentSpinAttackStrength(stack, mc.player) == 0)
            return 2.5f;
        return 0;
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (entity == mc.player || !entity.isAlive() || entity.isSpectator() || FriendUtils.isFriend(entity)) return false;
        return switch (entity) {
            case PlayerEntity ignored -> targetType.isSelected("Players");
            case AnimalEntity ignored -> targetType.isSelected("Animals");
            case MobEntity ignored -> targetType.isSelected("Mobs");
            case ArmorStandEntity ignored -> targetType.isSelected("Armor Stand");
            default -> false;
        };
    }

    private double crosshairDistance(Vec3d origin, LivingEntity target) {
        Angle aim = angle(target.getBoundingBox().getCenter().subtract(origin));
        return Math.hypot(MathHelper.wrapDegrees(aim.getYaw() - mc.player.getYaw()),
                aim.getPitch() - mc.player.getPitch());
    }

    private static Angle angle(Vec3d direction) {
        return new Angle((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)),
                (float) -Math.toDegrees(Math.atan2(direction.y, Math.hypot(direction.x, direction.z))));
    }
}
