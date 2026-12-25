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
import thunder.hack.events.impl.EventTick;
import thunder.hack.features.modules.Module;
import thunder.hack.setting.Setting;
import thunder.hack.utility.player.InteractionUtility;
import thunder.hack.utility.player.InventoryUtility;
import thunder.hack.utility.player.MovementUtility;
import thunder.hack.utility.player.SearchInvResult;

import java.util.HashMap;
import java.util.Map;

public class ScaffoldLegit extends Module {
    // A conservative cadence: at most one placement every four ticks, and
    // never start another placement until the previous target is server-confirmed.
    private final Setting<Integer> placeDelay = new Setting<>("PlaceDelay", 4, 2, 10);
    private final Setting<Double> targetOffset = new Setting<>("TargetOffset", 0.65, 0.55, 0.75);
    private final Setting<Boolean> autoSwitch = new Setting<>("AutoSwitch", true);
    private final Setting<Boolean> requireSneak = new Setting<>("RequireSneak", true);

    private final Map<BlockPos, Integer> pendingPlacements = new HashMap<>();
    private int cooldown;

    public ScaffoldLegit() {
        super("ScaffoldLegit", Category.MOVEMENT);
    }

    @Override
    public void onEnable() {
        pendingPlacements.clear();
        cooldown = 0;
    }

    @Override
    public void onDisable() {
        pendingPlacements.clear();
        cooldown = 0;
    }

    @EventHandler
    public void onTick(EventTick event) {
        if (fullNullCheck() || mc.player.isSpectator() || mc.player.getAbilities().flying) return;

        // A placement remains pending until the server changes that exact cell.
        // Expire only as a recovery path; do not pipeline placements while waiting.
        pendingPlacements.entrySet().removeIf(entry ->
                !mc.world.getBlockState(entry.getKey()).isReplaceable()
                        || mc.player.age - entry.getValue() > 20);
        if (!pendingPlacements.isEmpty()) return;

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (requireSneak.getValue() && !mc.options.sneakKey.isPressed()) return;

        Vec3d direction = getBuildDirection();
        if (direction == null) return;

        // Pick the cell directly beyond the leading edge on the dominant axis.
        // The previous radial offset could jump diagonally into an unintended cell.
        double offset = targetOffset.getValue();
        BlockPos target;
        if (Math.abs(direction.x) >= Math.abs(direction.z)) {
            target = BlockPos.ofFloored(
                    mc.player.getX() + Math.copySign(offset, direction.x),
                    mc.player.getY() - 0.01,
                    mc.player.getZ()
            );
        } else {
            target = BlockPos.ofFloored(
                    mc.player.getX(),
                    mc.player.getY() - 0.01,
                    mc.player.getZ() + Math.copySign(offset, direction.z)
            );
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
                target, InteractionUtility.Interact.Vanilla, true
        );
        if (hit == null) {
            restoreSlot(previousSlot, block.slot());
            return;
        }

        // Verify the item context resolves to precisely the cell we selected.
        // This prevents a face/neighbor mismatch from placing a block elsewhere.
        ItemPlacementContext placementContext = ((BlockItem) mc.player.getMainHandStack().getItem())
                .getPlacementContext(new ItemPlacementContext(
                        mc.player, Hand.MAIN_HAND, mc.player.getMainHandStack(), hit
                ));
        if (placementContext == null || !placementContext.getBlockPos().equals(target)
                || !placementContext.canPlace()) {
            restoreSlot(previousSlot, block.slot());
            return;
        }

        boolean pulseSneak = mc.options.sneakKey.isPressed();
        if (pulseSneak) {
            mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                    mc.player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY
            ));
        }

        float[] angle = InteractionUtility.calculateAngle(
                InteractionUtility.getEyesPos(mc.player), hit.getPos()
        );
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                angle[0], angle[1], mc.player.isOnGround()
        ));

        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        mc.player.swingHand(Hand.MAIN_HAND);
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                mc.player.getYaw(), mc.player.getPitch(), mc.player.isOnGround()
        ));

        pendingPlacements.put(target.toImmutable(), mc.player.age);
        cooldown = placeDelay.getValue();

        if (pulseSneak) {
            mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                    mc.player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY
            ));
        }
        restoreSlot(previousSlot, block.slot());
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
                !stack.isEmpty() && stack.getItem() instanceof BlockItem
        );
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
