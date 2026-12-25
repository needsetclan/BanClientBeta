package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import thunder.hack.events.impl.EventPostSync;
import thunder.hack.events.impl.EventSync;
import thunder.hack.events.impl.EventTick;
import thunder.hack.features.modules.Module;
import thunder.hack.setting.Setting;
import thunder.hack.utility.player.InteractionUtility;
import thunder.hack.utility.player.InventoryUtility;
import thunder.hack.utility.player.MovementUtility;
import thunder.hack.utility.player.SearchInvResult;

public class ScaffoldLegit extends Module {
    private final Setting<Integer> placeDelay = new Setting<>("PlaceDelay", 4, 2, 10);
    private final Setting<Double> targetOffset = new Setting<>("TargetOffset", 0.65, 0.55, 0.75);
    private final Setting<Boolean> autoSwitch = new Setting<>("AutoSwitch", true);
    private final Setting<Boolean> autoSneak = new Setting<>("AutoSneak", true);

    private BlockPos pendingPlacement;
    private int pendingSince;
    private int cooldown;
    private BlockPos plannedTarget;
    private BlockHitResult plannedHit;
    private float originalYaw;
    private float originalPitch;
    private float targetYaw;
    private float targetPitch;
    private boolean rotationApplied;
    private boolean serverSneaking;
    private boolean releaseSneakForStep;
    private int stepReleaseTicks;

    public ScaffoldLegit() {
        super("ScaffoldLegit", Category.MOVEMENT);
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onDisable() {
        restoreRotation();
        setServerSneak(false);
        resetState();
    }

    private void resetState() {
        pendingPlacement = null;
        pendingSince = 0;
        cooldown = 0;
        plannedTarget = null;
        plannedHit = null;
        rotationApplied = false;
        releaseSneakForStep = false;
        stepReleaseTicks = 0;
    }

    @EventHandler
    public void onTick(EventTick event) {
        if (fullNullCheck()) {
            restoreRotation();
            setServerSneak(false);
            resetState();
            return;
        }
        if (mc.player.isSpectator() || mc.player.getAbilities().flying) return;

        if (pendingPlacement != null) {
            if (!mc.world.getBlockState(pendingPlacement).isReplaceable()) {
                pendingPlacement = null;
                cooldown = placeDelay.getValue();
                releaseSneakForStep = true;
                stepReleaseTicks = 1;
            } else if (mc.player.age - pendingSince > 20) {
                pendingPlacement = null;
                cooldown = placeDelay.getValue();
            } else {
                return;
            }
        }

        if (releaseSneakForStep && stepReleaseTicks > 0) {
            setServerSneak(false);
            stepReleaseTicks--;
            return;
        }
        if (releaseSneakForStep) {
            releaseSneakForStep = false;
            setServerSneak(true);
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (autoSneak.getValue()) setServerSneak(true);
    }

    @EventHandler
    public void onPreSync(EventSync event) {
        restoreRotation();
        plannedTarget = null;
        plannedHit = null;
        if (fullNullCheck() || mc.player.isSpectator() || mc.player.getAbilities().flying
                || pendingPlacement != null || cooldown > 0) return;

        Vec3d direction = getBuildDirection();
        if (direction == null) return;

        double offset = targetOffset.getValue();
        BlockPos target;
        if (Math.abs(direction.x) >= Math.abs(direction.z)) {
            target = BlockPos.ofFloored(mc.player.getX() + Math.copySign(offset, direction.x),
                    mc.player.getY() - 0.01, mc.player.getZ());
        } else {
            target = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() - 0.01,
                    mc.player.getZ() + Math.copySign(offset, direction.z));
        }
        if (!mc.world.getBlockState(target).isReplaceable()) return;

        SearchInvResult block = findBlock();
        if (!block.found()) return;
        int previousSlot = mc.player.getInventory().selectedSlot;
        if (block.slot() < 9 && block.slot() != previousSlot) {
            if (!autoSwitch.getValue()) return;
            InventoryUtility.switchToSilent(block.slot());
        } else if (!(mc.player.getMainHandStack().getItem() instanceof BlockItem)) {
            return;
        }

        BlockHitResult hit = InteractionUtility.getPlaceResult(
                target, InteractionUtility.Interact.Vanilla, true);
        if (hit == null || !(mc.player.getMainHandStack().getItem() instanceof BlockItem blockItem)) {
            restoreSlot(previousSlot, block.slot());
            return;
        }

        ItemPlacementContext context = blockItem.getPlacementContext(
                new ItemPlacementContext(mc.player, Hand.MAIN_HAND, mc.player.getMainHandStack(), hit));
        if (context == null || !context.getBlockPos().equals(target) || !context.canPlace()) {
            restoreSlot(previousSlot, block.slot());
            return;
        }

        float[] angle = InteractionUtility.calculateAngle(
                InteractionUtility.getEyesPos(mc.player), hit.getPos());
        originalYaw = mc.player.getYaw();
        originalPitch = mc.player.getPitch();
        targetYaw = angle[0];
        targetPitch = angle[1];
        plannedTarget = target.toImmutable();
        plannedHit = hit;
        mc.player.setYaw(targetYaw);
        mc.player.setPitch(targetPitch);
        rotationApplied = true;
    }

    @EventHandler
    public void onPostSync(EventPostSync event) {
        if (plannedTarget == null || plannedHit == null || fullNullCheck()) {
            restoreRotation();
            return;
        }

        SearchInvResult block = findBlock();
        if (!block.found()) {
            restoreRotation();
            return;
        }
        int previousSlot = mc.player.getInventory().selectedSlot;
        if (block.slot() < 9 && block.slot() != previousSlot) {
            if (!autoSwitch.getValue()) {
                restoreRotation();
                return;
            }
            InventoryUtility.switchToSilent(block.slot());
        }

        try {
            if (!(mc.player.getMainHandStack().getItem() instanceof BlockItem blockItem)) return;
            ItemPlacementContext context = blockItem.getPlacementContext(
                    new ItemPlacementContext(mc.player, Hand.MAIN_HAND, mc.player.getMainHandStack(), plannedHit));
            if (context == null || !context.getBlockPos().equals(plannedTarget) || !context.canPlace()) return;

            // Rotation is part of the placement transaction: send it immediately
            // before the vanilla interaction packet, then restore the camera.
            mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                    targetYaw, targetPitch, mc.player.isOnGround()));
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, plannedHit);
            mc.player.swingHand(Hand.MAIN_HAND);
            pendingPlacement = plannedTarget.toImmutable();
            pendingSince = mc.player.age;
            cooldown = placeDelay.getValue();
        } finally {
            restoreSlot(previousSlot, block.slot());
            restoreRotation();
            plannedTarget = null;
            plannedHit = null;
        }
    }

    private void setServerSneak(boolean sneak) {
        if (!autoSneak.getValue() || mc.player == null || mc.player.networkHandler == null) return;
        if (serverSneaking == sneak) return;
        mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player,
                sneak ? ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY
                        : ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));
        serverSneaking = sneak;
    }

    private void restoreRotation() {
        if (!rotationApplied || mc.player == null) return;
        mc.player.setYaw(originalYaw);
        mc.player.setPitch(originalPitch);
        rotationApplied = false;
    }

    private void restoreSlot(int previousSlot, int usedSlot) {
        if (autoSwitch.getValue() && usedSlot < 9 && usedSlot != previousSlot) {
            InventoryUtility.switchToSilent(previousSlot);
        }
    }

    private SearchInvResult findBlock() {
        if (mc.player.getMainHandStack().getItem() instanceof BlockItem) {
            return new SearchInvResult(mc.player.getInventory().selectedSlot, true,
                    mc.player.getMainHandStack());
        }
        if (!autoSwitch.getValue()) return SearchInvResult.notFound();
        return InventoryUtility.findInHotBar(stack ->
                !stack.isEmpty() && stack.getItem() instanceof BlockItem);
    }

    private Vec3d getBuildDirection() {
        double[] movement = MovementUtility.forward(1.0);
        double x = movement[0];
        double z = movement[1];
        double length = Math.hypot(x, z);
        if (length < 1.0E-4) {
            double yaw = Math.toRadians(mc.player.getYaw());
            x = -Math.sin(yaw);
            z = Math.cos(yaw);
            length = 1.0;
        }
        return new Vec3d(x / length, 0.0, z / length);
    }
}
