package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import net.minecraft.item.BlockItem;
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
    private final Setting<Integer> placeDelay = new Setting<>("PlaceDelay", 1, 0, 5);
    private final Setting<Double> targetOffset = new Setting<>("TargetOffset", 0.8, 0.55, 1.15);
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

        pendingPlacements.entrySet().removeIf(entry -> {
            int age = mc.player.age - entry.getValue();
            return age > 12 || !mc.world.getBlockState(entry.getKey()).isReplaceable();
        });

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        // Legit mode is deliberately user-driven: holding Shift arms the bridge.
        if (requireSneak.getValue() && !mc.options.sneakKey.isPressed()) return;

        Vec3d direction = getBuildDirection();
        if (direction == null) return;

        double reach = targetOffset.getValue();
        BlockPos target = BlockPos.ofFloored(
                mc.player.getX() + direction.x * reach,
                mc.player.getY() - 0.01,
                mc.player.getZ() + direction.z * reach
        );

        if (!mc.world.getBlockState(target).isReplaceable() || pendingPlacements.containsKey(target)) return;

        SearchInvResult block = findBlock();
        if (!block.found()) return;

        BlockHitResult hit = InteractionUtility.getPlaceResult(
                target, InteractionUtility.Interact.Vanilla, true
        );
        if (hit == null) return;

        int previousSlot = mc.player.getInventory().selectedSlot;
        if (autoSwitch.getValue() && block.slot() < 9 && block.slot() != previousSlot) {
            InventoryUtility.switchToSilent(block.slot());
        } else if (!(mc.player.getMainHandStack().getItem() instanceof BlockItem)) {
            return;
        }

        // Release server-side sneak for the interaction, then immediately re-arm it.
        // The camera is not moved: only the outgoing look packet is aimed at the block face.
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
        // Restore the player's real view immediately after the interaction so the
        // server does not keep the placement angle while the player walks forward.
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

        if (autoSwitch.getValue() && block.slot() < 9 && block.slot() != previousSlot) {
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
            // With no movement input, use the direction the player is facing.
            double yaw = Math.toRadians(mc.player.getYaw());
            x = -Math.sin(yaw);
            z = Math.cos(yaw);
            length = 1.0;
        }

        return new Vec3d(x / length, 0.0, z / length);
    }
}
