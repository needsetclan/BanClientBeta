/*
 * ScaffoldCA is an independent, clean implementation for BanClient Beta.
 * Its placement flow is informed by the public CatLean Scaffold feature
 * (https://github.com/archclientdev/catlean, GPL-3.0), while using BanClient's
 * native interaction, inventory, movement and rendering utilities.
 * The decompiled CatLean source was not copied because it contains obfuscated
 * dependencies and incomplete decompilation output.
 */
package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import net.minecraft.item.BlockItem;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import java.util.ArrayList;
import thunder.hack.events.impl.EventMove;
import thunder.hack.events.impl.EventPostSync;
import thunder.hack.events.impl.EventSync;
import thunder.hack.features.modules.Module;
import thunder.hack.features.modules.client.HudEditor;
import thunder.hack.setting.Setting;
import thunder.hack.setting.impl.ColorSetting;
import thunder.hack.setting.impl.SettingGroup;
import thunder.hack.utility.player.InteractionUtility;
import thunder.hack.utility.player.InventoryUtility;
import thunder.hack.utility.player.MovementUtility;
import thunder.hack.utility.player.SearchInvResult;
import thunder.hack.utility.render.BlockAnimationUtility;

import java.util.List;
import java.util.HashMap;
import java.util.Map;


import static thunder.hack.utility.player.InteractionUtility.BlockPosWithFacing;
import static thunder.hack.utility.player.InteractionUtility.checkNearBlocks;

public class ScaffoldCA extends Module {
    private final Setting<Switch> autoSwitch = new Setting<>("Switch", Switch.Silent);
    private final Setting<Boolean> rotate = new Setting<>("Rotate", true);
    private final Setting<Timing> timing = new Setting<>("Timing", Timing.Grim);
    private final Setting<Boolean> legit = new Setting<>("Legit", true);
    // CatLean's save-angles option: restore the player's visible view after the
    // placement transaction instead of leaving the camera locked to the support face.
    private final Setting<Boolean> saveAngles = new Setting<>("SaveAngles", true);
    // CatLean-compatible height lock: keep placing on the last successfully used Y level.
    private final Setting<Boolean> keepHeight = new Setting<>("KeepHeight", false);
    private final Setting<Boolean> airPlace = new Setting<>("AirPlace", false);
    private final Setting<Boolean> clamp = new Setting<>("Clamp", true);
    private final Setting<Boolean> telly = new Setting<>("Telly", false);
    private final Setting<Boolean> grimBlockFly = new Setting<>("GrimBlockFly", false);
    private final Setting<Boolean> grimSilent = new Setting<>("GrimSilent", false);
    private final Setting<Boolean> allowShift = new Setting<>("AllowShift", false);
    private final Setting<Boolean> tower = new Setting<>("Tower", true);
    private final Setting<Boolean> safewalk = new Setting<>("SafeWalk", false);
    private final Setting<SettingGroup> renderCategory = new Setting<>("Render", new SettingGroup(false, 0));
    private final Setting<Boolean> render = new Setting<>("Render", true).addToGroup(renderCategory);
    private final Setting<BlockAnimationUtility.BlockRenderMode> renderMode = new Setting<>("RenderMode", BlockAnimationUtility.BlockRenderMode.All).addToGroup(renderCategory);
    private final Setting<BlockAnimationUtility.BlockAnimationMode> animationMode = new Setting<>("AnimationMode", BlockAnimationUtility.BlockAnimationMode.Fade).addToGroup(renderCategory);
    private final Setting<ColorSetting> renderFillColor = new Setting<>("RenderFillColor", new ColorSetting(HudEditor.getColor(0))).addToGroup(renderCategory);
    private final Setting<ColorSetting> renderLineColor = new Setting<>("RenderLineColor", new ColorSetting(HudEditor.getColor(0))).addToGroup(renderCategory);
    private final Setting<Integer> renderLineWidth = new Setting<>("RenderLineWidth", 2, 1, 5).addToGroup(renderCategory);

    private enum Switch {
        Normal, Silent
    }

    // CatLean's timing modes: vanilla client rotation, packet-first Grim
    // rotation, or sequential packet rotation followed by packet placement.
    private enum Timing {
        Sequential, Vanilla, Grim
    }

    private BlockPosWithFacing currentblock;
    private Vec3d currentAimPoint;
    private int prevY;
    private float savedYaw;
    private float savedPitch;
    private boolean anglesSaved;
    private boolean airPlaceTarget;
    private boolean silentRotationPending;
    private int placementSlot = -1;
    private float silentOriginalYaw;
    private float silentOriginalPitch;
    private float silentTargetYaw;
    private float silentTargetPitch;
    // Do not resend placement attempts while the server is still processing the cell.
    private final Map<BlockPos, Long> pendingPlacements = new HashMap<>();
    private static final long PLACEMENT_ACK_TIMEOUT_MS = 750L;

    public ScaffoldCA() {
        super("ScaffoldCA", Category.MOVEMENT);
    }

    @Override
    public void onEnable() {
        prevY = -999;
        anglesSaved = false;
    }

    @Override
    public void onDisable() {
        restoreAngles();
        restoreSilentRotation();
        currentblock = null;
        currentAimPoint = null;
        airPlaceTarget = false;
        pendingPlacements.clear();
    }

    private void restoreAngles() {
        if (!anglesSaved || mc.player == null) return;
        mc.player.setYaw(savedYaw);
        mc.player.setPitch(savedPitch);
        anglesSaved = false;
    }

    @EventHandler
    public void onMove(EventMove event) {
        if (fullNullCheck()) return;
        if (safewalk.getValue()) {
            double x = event.getX();
            double y = event.getY();
            double z = event.getZ();

            if (mc.player.isOnGround() && !mc.player.noClip) {
                double increment;
                for (increment = 0.05D; x != 0.0D && isOffsetBBEmpty(x, 0.0D); ) {
                    if (x < increment && x >= -increment) {
                        x = 0.0D;
                    } else if (x > 0.0D) {
                        x -= increment;
                    } else {
                        x += increment;
                    }
                }
                while (z != 0.0D && isOffsetBBEmpty(0.0D, z)) {
                    if (z < increment && z >= -increment) {
                        z = 0.0D;
                    } else if (z > 0.0D) {
                        z -= increment;
                    } else {
                        z += increment;
                    }
                }
                while (x != 0.0D && z != 0.0D && isOffsetBBEmpty(x, z)) {
                    if (x < increment && x >= -increment) {
                        x = 0.0D;
                    } else if (x > 0.0D) {
                        x -= increment;
                    } else {
                        x += increment;
                    }
                    if (z < increment && z >= -increment) {
                        z = 0.0D;
                    } else if (z > 0.0D) {
                        z -= increment;
                    } else {
                        z += increment;
                    }
                }
            }
            event.setX(x);
            event.setY(y);
            event.setZ(z);
            event.cancel();
        }
    }


    private boolean hasPlaceableBlock() {
        if (ScaffoldBlockItemSelection.isValid(mc.player.getOffHandStack())) return true;
        for (int slot = 0; slot < 9; slot++) {
            if (ScaffoldBlockItemSelection.isValid(mc.player.getInventory().getStack(slot))) return true;
        }
        return false;
    }

    @EventHandler
    public void onPre(EventSync e) {
        preAction();
    }

    public void preAction() {
        currentblock = null;
        currentAimPoint = null;
        airPlaceTarget = false;

        if (mc.player.isSneaking() && !allowShift.getValue()) return;

        if (prePlace(false) == -1) return;

        // Remember the ground-level placement row before a Telly jump. While
        // airborne, keep targeting this row instead of following the player's
        // rising Y coordinate (which would turn a forward bridge into a tower).
        if (prevY == -999 || (telly.getValue() && mc.player.isOnGround() && MovementUtility.isMoving())
                || (mc.options.jumpKey.isPressed() && !MovementUtility.isMoving())) {
            prevY = (int) Math.floor(mc.player.getY() - 1);
        }

        boolean useLockedHeight = prevY != -999
                && (keepHeight.getValue() || (telly.getValue() && MovementUtility.isMoving()));
        int targetY = useLockedHeight ? prevY : (int) Math.floor(mc.player.getY() - 1);

        // Keep the placement cell anchored to the player's feet column.
        // A one-tick velocity prediction often remains inside the already
        // occupied support block at normal walking speed, so CatLean-style
        // replaceability validation rejects the target before support search.
        BlockPos blockPos2 = new BlockPos(
                (int) Math.floor(mc.player.getX()),
                targetY,
                (int) Math.floor(mc.player.getZ()));

        if (!mc.world.getBlockState(blockPos2).isReplaceable()) return;

        currentblock = checkNearBlocksExtended(blockPos2);
        if (currentblock == null && !legit.getValue() && (airPlace.getValue()
                || (grimBlockFly.getValue() && !mc.player.isOnGround() && MovementUtility.isMoving()))) {
            currentblock = new BlockPosWithFacing(blockPos2, net.minecraft.util.math.Direction.UP);
            airPlaceTarget = true;
        }
        if (currentblock != null) {
            BlockPos placementCell = currentblock.position().offset(currentblock.facing());
            Long pendingSince = pendingPlacements.get(placementCell);
            if (pendingSince != null) {
                if (!mc.world.getBlockState(placementCell).isReplaceable()) {
                    pendingPlacements.remove(placementCell);
                } else if (System.currentTimeMillis() - pendingSince < PLACEMENT_ACK_TIMEOUT_MS) {
                    currentblock = null;
                    return;
                } else {
                    // The server did not acknowledge the placement in time;
                    // allow a retry rather than permanently locking the cell.
                    pendingPlacements.remove(placementCell);
                }
            }
            if (saveAngles.getValue() && rotate.getValue() && !anglesSaved) {
                savedYaw = mc.player.getYaw();
                savedPitch = mc.player.getPitch();
                anglesSaved = true;
            }
            currentAimPoint = getPlacementHitPoint();
            if (currentAimPoint == null) {
                currentblock = null;
                return;
            }
            if (rotate.getValue()) {
                float[] rotations = quantizeRotation(
                        InteractionUtility.calculateAngle(InteractionUtility.getEyesPos(mc.player), currentAimPoint));
                boolean packetRotation = grimSilent.getValue()
                        || timing.is(Timing.Grim) || timing.is(Timing.Sequential);
                if (packetRotation) {
                    silentOriginalYaw = mc.player.getYaw();
                    silentOriginalPitch = mc.player.getPitch();
                    silentTargetYaw = rotations[0];
                    silentTargetPitch = rotations[1];
                    silentRotationPending = true;
                    // Keep the target rotation queued until postAction. The vanilla
                    // movement packet is sent between EventSync and EventPostSync and
                    // would otherwise overwrite this look before interactBlock.
                } else {
                    mc.player.setYaw(rotations[0]);
                    mc.player.setPitch(rotations[1]);
                }
            }
        }
    }

    @EventHandler
    public void onPost(EventPostSync e) {
        postAction();
    }

    public void postAction() {
        // Do not reject placement because a nearby support block intersects a
        // box shifted below the player. That incorrectly blocks edge placement
        // while the player is still partially standing on the previous block.

        if (currentblock == null) {
            restoreAngles();
            restoreSilentRotation();
            return;
        }

        int prevItem = prePlace(true);
        if (prevItem == -1) {
            restoreAngles();
            restoreSilentRotation();
            return;
        }

        if (prevItem != -1) {
            BlockHitResult bhr;

            if (currentAimPoint == null) {
                postPlace(prevItem);
                restoreAngles();
                restoreSilentRotation();
                return;
            }

            // Use the support face selected by the scaffold search directly.
            // A second strict raycast here can reject a valid placement because
            // of tiny rotation/shape rounding differences.
            bhr = new BlockHitResult(currentAimPoint, currentblock.facing(), currentblock.position(), false);

            boolean sneak = InteractionUtility.needSneak(mc.world.getBlockState(bhr.getBlockPos()).getBlock()) && !mc.player.isSneaking();

            if (sneak)
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY));

            // CatLean performs the normal interaction-manager transaction as
            // well as its packet-side slot handling. Sending only a raw
            // PlayerInteractBlock packet skips vanilla client prediction:
            // the target remains replaceable locally until the server update
            // arrives, so Scaffold can repeatedly hit the same cell.
            Hand hand = prevItem == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
            int localSlot = mc.player.getInventory().selectedSlot;
            boolean temporarySilentSlot = autoSwitch.is(Switch.Silent)
                    && hand == Hand.MAIN_HAND && placementSlot >= 0;
            if (temporarySilentSlot)
                mc.player.getInventory().selectedSlot = placementSlot;
            // Send the scaffold look after the vanilla movement packet and
            // immediately before interaction. Sending it in preAction is too early:
            // sendMovementPackets can overwrite it with the camera rotation.
            if (silentRotationPending) {
                mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                        silentTargetYaw, silentTargetPitch, mc.player.isOnGround()));
            }

            // CatLean applies its Telly velocity adjustment immediately before
            // the block interaction, not after the interaction has been sent.
            applyTellyMotion();
            BlockPos attemptedCell = bhr.getBlockPos().offset(bhr.getSide());
            try {
                mc.interactionManager.interactBlock(mc.player, hand, bhr);
                // Track the actual destination cell, not the support block.
                // This prevents duplicate packets while waiting for the server update.
                pendingPlacements.put(attemptedCell, System.currentTimeMillis());
            } finally {
                if (temporarySilentSlot)
                    mc.player.getInventory().selectedSlot = localSlot;
            }

            mc.player.networkHandler.sendPacket(new HandSwingC2SPacket(prevItem == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND));

            // Tower/Telly motion is tied to a real placement attempt, not merely
            // to finding a candidate support block.
            // Store the Y of the block being placed, not the support block's Y.
            prevY = currentblock.position().offset(currentblock.facing()).getY();

            if (sneak)
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));

            if (render.getValue())
                BlockAnimationUtility.renderBlock(currentblock.position(), renderLineColor.getValue().getColorObject(), renderLineWidth.getValue(), renderFillColor.getValue().getColorObject(), animationMode.getValue(), renderMode.getValue());

            postPlace(prevItem);
            restoreAngles();
            restoreSilentRotation();
        }
    }

    /**
     * Clamp the interaction point to an actual outline-shape face. This is
     * important for slabs, stairs and other partial blocks; the geometric
     * center of a full cube is not always a valid point on their support face.
     */
    private Vec3d getPlacementHitPoint() {
        BlockPos pos = currentblock.position();
        Direction face = currentblock.facing();
        Vec3d eye = InteractionUtility.getEyesPos(mc.player);
        if (airPlaceTarget) return pos.toCenterPos().add(new Vec3d(face.getUnitVector()).multiply(0.5));

        // CatLean's Legit targeting scans the visible support face in 0.1
        // increments and rejects points hidden by another block or out of reach.
        if (legit.getValue()) {
            Vec3d visiblePoint = InteractionUtility.getVisibleDirectionPoint(face, pos, 0.0f, 6.0f);
            if (visiblePoint != null) return visiblePoint;
        }

        List<Box> boxes = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos).getBoundingBoxes();
        if (boxes.isEmpty()) return null;

        List<Vec3d> candidates = new ArrayList<>();
        for (Box box : boxes) {
            double plane = switch (face.getAxis()) {
                case X -> face.getDirection() == Direction.AxisDirection.POSITIVE ? box.maxX : box.minX;
                case Y -> face.getDirection() == Direction.AxisDirection.POSITIVE ? box.maxY : box.minY;
                case Z -> face.getDirection() == Direction.AxisDirection.POSITIVE ? box.maxZ : box.minZ;
            };
            // Clamp keeps the hit away from shape edges (more reliable on
            // slabs/stairs); disabling it allows near-edge placement points.
            double[] samples = clamp.getValue()
                    ? new double[]{0.15, 0.5, 0.85}
                    : new double[]{0.02, 0.5, 0.98};
            for (double a : samples) for (double b : samples) {
                Vec3d point = switch (face.getAxis()) {
                    case X -> new Vec3d(pos.getX() + plane, pos.getY() + box.minY + (box.maxY - box.minY) * a,
                            pos.getZ() + box.minZ + (box.maxZ - box.minZ) * b);
                    case Y -> new Vec3d(pos.getX() + box.minX + (box.maxX - box.minX) * a, pos.getY() + plane,
                            pos.getZ() + box.minZ + (box.maxZ - box.minZ) * b);
                    case Z -> new Vec3d(pos.getX() + box.minX + (box.maxX - box.minX) * a,
                            pos.getY() + box.minY + (box.maxY - box.minY) * b, pos.getZ() + plane);
                };
                candidates.add(point);
            }
        }
        if (candidates.isEmpty()) return null;

        Vec3d best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Vec3d point : candidates) {
            // Keep the candidate selection permissive: the support search
            // already supplies a valid neighbour face. A strict collider
            // raycast here can reject every sample on partial block shapes,
            // leaving Scaffold with no placement target at all.
            float[] angle = InteractionUtility.calculateAngle(eye, point);
            double yaw = Math.abs(MathHelper.wrapDegrees(angle[0] - mc.player.getYaw()));
            double pitch = Math.abs(angle[1] - mc.player.getPitch());
            double score = yaw + pitch;
            if (score < bestScore) {
                bestScore = score;
                best = point;
            }
        }
        return best;
    }

    // Match CatLean's mouse-sensitivity GCD rotation quantization so the
    // server receives angles that correspond to valid client mouse steps.
    private float[] quantizeRotation(float[] rotation) {
        double sensitivity = mc.options.getMouseSensitivity().getValue();
        double gcd = Math.pow(sensitivity * 0.6 + 0.2, 3.0) * 8.0 * 0.15;
        if (gcd <= 0.0) return rotation;

        // CatLean quantizes from the previous tick's rotation, not the
        // mutable camera angles. This keeps packet rotations aligned to the
        // same mouse-sensitivity step sequence used by the client.
        float baseYaw = mc.player.lastYaw;
        float basePitch = mc.player.lastPitch;
        float yawDelta = MathHelper.wrapDegrees(rotation[0] - baseYaw);
        float pitchDelta = MathHelper.wrapDegrees(rotation[1] - basePitch);
        float yaw = baseYaw + (float) (Math.round(yawDelta / gcd) * gcd);
        float pitch = MathHelper.clamp(
                basePitch + (float) (Math.round(pitchDelta / gcd) * gcd),
                -90.0f, 90.0f);
        return new float[]{yaw, pitch};
    }

    private void applyTellyMotion() {
        if (!telly.getValue() || !mc.options.jumpKey.isPressed() || !MovementUtility.isMoving()) return;

        Vec3d velocity = mc.player.getVelocity();
        double height = mc.player.getY() - Math.floor(mc.player.getY());
        if (mc.player.isOnGround()) {
            mc.player.setVelocity(velocity.x, 0.42, velocity.z);
        } else if (height >= 0.78 && velocity.y < 0.1) {
            mc.player.setVelocity(velocity.x, -0.28, velocity.z);
        }
    }

    private void restoreSilentRotation() {
        if (!silentRotationPending || mc.player == null || mc.player.networkHandler == null) return;
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                silentOriginalYaw, silentOriginalPitch, mc.player.isOnGround()));
        silentRotationPending = false;
    }

    /**
     * CatLean's support search order. Keep the candidate order stable: the
     * nearest block directly under/around the target takes priority over
     * farther supports, and lower supports are checked only after same-level
     * neighbours.
     */
    /**
     * Exact CatLean candidate order: same-level neighbours first, then
     * directly-below and below-adjacent supports.
     */
    private BlockPosWithFacing checkNearBlocksExtended(BlockPos blockPos) {
        BlockPos[] offsets = {
                new BlockPos(0, 0, 0),
                new BlockPos(-1, 0, 0),
                new BlockPos(1, 0, 0),
                new BlockPos(0, 0, 1),
                new BlockPos(0, 0, -1),
                new BlockPos(-2, 0, 0),
                new BlockPos(2, 0, 0),
                new BlockPos(0, 0, 2),
                new BlockPos(0, 0, -2),
                new BlockPos(0, -1, 0),
                new BlockPos(1, -1, 0),
                new BlockPos(-1, -1, 0),
                new BlockPos(0, -1, 1),
                new BlockPos(0, -1, -1)
        };

        for (BlockPos offset : offsets) {
            BlockPos candidate = blockPos.add(offset);

            // CatLean validates each candidate placement cell before looking
            // for a neighbour. Without this guard, an occupied cell can be
            // selected merely because it has a solid neighbour; the server
            // then rejects the interaction and Scaffold appears to stop.
            if (!mc.world.getBlockState(candidate).isReplaceable()) continue;

            BlockPosWithFacing support = checkNearBlocks(candidate);
            if (support != null) return support;
        }
        return null;
    }

    private int prePlace(boolean swap) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null)
            return -1;

        placementSlot = -1;
        if (mc.player.getOffHandStack().getItem() instanceof BlockItem
                && ScaffoldBlockItemSelection.isValid(mc.player.getOffHandStack()))
            return placementSlot = -2;

        if (ScaffoldBlockItemSelection.isValid(mc.player.getMainHandStack())) {
            placementSlot = mc.player.getInventory().selectedSlot;
            return placementSlot;
        }

        int prevSlot = mc.player.getInventory().selectedSlot;

        SearchInvResult hotbarResult = InventoryUtility.findInHotBar(ScaffoldBlockItemSelection::isValid);
        SearchInvResult invResult = InventoryUtility.findInInventory(ScaffoldBlockItemSelection::isValid);

        // Do not continue into placement with an arbitrary held item. The old
        // implementation returned the selected slot even when no block existed.
        if (!hotbarResult.found() && !invResult.found()) return -1;
        if (hotbarResult.found()) placementSlot = hotbarResult.slot();
        if (swap)
            switch (autoSwitch.getValue()) {
                case Normal -> {
                    if (hotbarResult.found()) hotbarResult.switchTo();
                    else return -1;
                }
                case Silent -> {
                    if (hotbarResult.found()) InventoryUtility.switchToSilent(hotbarResult.slot());
                    else return -1;
                }
            }

        return prevSlot;
    }

    private void postPlace(int prevSlot) {
        if (prevSlot == -1 || prevSlot == -2)
            return;

        switch (autoSwitch.getValue()) {
            case Silent -> InventoryUtility.switchToSilent(prevSlot);
        }
    }

    private boolean isOffsetBBEmpty(double x, double z) {
        // SafeWalk probes one block below the player's future footprint.
        // Two blocks down can report a supported edge as empty and make the
        // movement clamp behave unpredictably.
        return !mc.world.getBlockCollisions(mc.player,
                mc.player.getBoundingBox().expand(-0.1, 0, -0.1).offset(x, -1.0, z)).iterator().hasNext();
    }
}
