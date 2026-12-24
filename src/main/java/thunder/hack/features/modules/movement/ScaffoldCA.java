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
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;
import thunder.hack.events.impl.EventMove;
import thunder.hack.events.impl.EventPostSync;
import thunder.hack.events.impl.EventSync;
import thunder.hack.features.modules.Module;
import thunder.hack.features.modules.client.HudEditor;
import thunder.hack.setting.Setting;
import thunder.hack.setting.impl.ColorSetting;
import thunder.hack.setting.impl.SettingGroup;
import thunder.hack.utility.Timer;
import thunder.hack.utility.player.InteractionUtility;
import thunder.hack.utility.player.InventoryUtility;
import thunder.hack.utility.player.MovementUtility;
import thunder.hack.utility.player.SearchInvResult;
import thunder.hack.utility.render.BlockAnimationUtility;

import java.util.List;


import static thunder.hack.utility.player.InteractionUtility.BlockPosWithFacing;
import static thunder.hack.utility.player.InteractionUtility.checkNearBlocks;

public class ScaffoldCA extends Module {
    private final Setting<InteractionUtility.PlaceMode> placeMode = new Setting<>("PlaceMode", InteractionUtility.PlaceMode.Normal);
    private final Setting<Switch> autoSwitch = new Setting<>("Switch", Switch.Silent);
    private final Setting<Boolean> rotate = new Setting<>("Rotate", true);
    private final Setting<Timing> timing = new Setting<>("Timing", Timing.Grim);
    private final Setting<Boolean> legit = new Setting<>("Legit", true);
    private final Setting<RotationMode> rotationMode = new Setting<>("RotationMode", RotationMode.Stabilized, v -> rotate.getValue());
    // CatLean's save-angles option: restore the player's visible view after the
    // placement transaction instead of leaving the camera locked to the support face.
    private final Setting<Boolean> saveAngles = new Setting<>("SaveAngles", true);
    private final Setting<Boolean> lockY = new Setting<>("LockY", false);
    // CatLean-compatible height lock: keep placing on the last successfully used Y level.
    private final Setting<Boolean> keepHeight = new Setting<>("KeepHeight", false);
    private final Setting<Boolean> airPlace = new Setting<>("AirPlace", false);
    private final Setting<Boolean> clamp = new Setting<>("Clamp", true);
    private final Setting<Boolean> telly = new Setting<>("Telly", false);
    private final Setting<Boolean> grimBlockFly = new Setting<>("GrimBlockFly", false);
    private final Setting<Boolean> grimSilent = new Setting<>("GrimSilent", false);
    private final Setting<Boolean> onlyNotHoldingSpace = new Setting<>("OnlyNotHoldingSpace", false, v -> lockY.getValue());
    private final Setting<Boolean> allowShift = new Setting<>("WorkWhileSneaking", false);
    private final Setting<TowerMode> towerMode = new Setting<>("TowerMode", TowerMode.None);
    private final Setting<Boolean> tower = new Setting<>("LegacyTower", true, v -> towerMode.is(TowerMode.None));
    private final Setting<Float> towerMotion = new Setting<>("TowerMotion", 0.42f, 0.0f, 1.0f, v -> towerMode.is(TowerMode.Motion));
    private final Setting<Float> towerTriggerHeight = new Setting<>("TowerTriggerHeight", 0.78f, 0.76f, 1.0f, v -> towerMode.is(TowerMode.Motion));
    private final Setting<Float> towerSlow = new Setting<>("TowerSlow", 1.0f, 0.0f, 3.0f, v -> towerMode.is(TowerMode.Motion));
    private final Setting<Float> towerPulldownTrigger = new Setting<>("TowerPulldownTrigger", 0.1f, 0.0f, 0.2f, v -> towerMode.is(TowerMode.Pulldown));
    private final Setting<Boolean> safewalk = new Setting<>("SafeWalk", false);
    private final Setting<SettingGroup> renderCategory = new Setting<>("Render", new SettingGroup(false, 0));
    private final Setting<Boolean> render = new Setting<>("Render", true).addToGroup(renderCategory);
    private final Setting<BlockAnimationUtility.BlockRenderMode> renderMode = new Setting<>("RenderMode", BlockAnimationUtility.BlockRenderMode.All).addToGroup(renderCategory);
    private final Setting<BlockAnimationUtility.BlockAnimationMode> animationMode = new Setting<>("AnimationMode", BlockAnimationUtility.BlockAnimationMode.Fade).addToGroup(renderCategory);
    private final Setting<ColorSetting> renderFillColor = new Setting<>("RenderFillColor", new ColorSetting(HudEditor.getColor(0))).addToGroup(renderCategory);
    private final Setting<ColorSetting> renderLineColor = new Setting<>("RenderLineColor", new ColorSetting(HudEditor.getColor(0))).addToGroup(renderCategory);
    private final Setting<Integer> renderLineWidth = new Setting<>("RenderLineWidth", 2, 1, 5).addToGroup(renderCategory);

    private enum Switch {
        Normal, Silent, Inventory, None
    }

    // CatLean's timing modes: vanilla client rotation, packet-first Grim
    // rotation, or sequential packet rotation followed by packet placement.
    private enum Timing {
        Sequential, Vanilla, Grim
    }

    private enum TowerMode {
        None, Motion, Pulldown
    }

    private enum RotationMode {
        Center, NearestRotation, Stabilized, Random, EdgePoint
    }

    private final Timer timer = new Timer();
    private BlockPosWithFacing currentblock;
    private Vec3d currentAimPoint;
    private int prevY;
    private float savedYaw;
    private float savedPitch;
    private boolean anglesSaved;
    private boolean airPlaceTarget;
    private boolean silentRotationPending;
    private float silentOriginalYaw;
    private float silentOriginalPitch;
    private float silentTargetYaw;
    private float silentTargetPitch;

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
        if (!mc.options.jumpKey.isPressed()) timer.reset();

        if (mc.player.isSneaking() && !allowShift.getValue()) return;

        if (prePlace(false) == -1) return;

        if (mc.options.jumpKey.isPressed() && !MovementUtility.isMoving())
            prevY = (int) (Math.floor(mc.player.getY() - 1));

        boolean useLockedHeight = (lockY.getValue() || keepHeight.getValue())
                && prevY != -999
                && (!onlyNotHoldingSpace.getValue() || !mc.options.jumpKey.isPressed());
        BlockPos blockPos2 = useLockedHeight
                ? BlockPos.ofFloored(mc.player.getX(), prevY, mc.player.getZ())
                : new BlockPos((int) Math.floor(mc.player.getX()),
                        (int) (Math.floor(mc.player.getY() - 1)), (int) Math.floor(mc.player.getZ()));

        if (!mc.world.getBlockState(blockPos2).isReplaceable()) return;

        currentblock = checkNearBlocksExtended(blockPos2);
        if (currentblock == null && !legit.getValue() && (airPlace.getValue()
                || (grimBlockFly.getValue() && !mc.player.isOnGround() && MovementUtility.isMoving()))) {
            currentblock = new BlockPosWithFacing(blockPos2, net.minecraft.util.math.Direction.UP);
            airPlaceTarget = true;
        }
        if (currentblock != null) {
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
                float[] rotations = InteractionUtility.calculateAngle(InteractionUtility.getEyesPos(mc.player), currentAimPoint);
                boolean packetRotation = grimSilent.getValue()
                        || timing.is(Timing.Grim) || timing.is(Timing.Sequential);
                if (packetRotation) {
                    silentOriginalYaw = mc.player.getYaw();
                    silentOriginalPitch = mc.player.getPitch();
                    silentTargetYaw = rotations[0];
                    silentTargetPitch = rotations[1];
                    silentRotationPending = true;
                    mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                            silentTargetYaw, silentTargetPitch, mc.player.isOnGround()));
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

            // Match LiquidBounce's placement contract: interact with the block
            // the current server-facing rotation actually ray-traces, not with a
            // synthetic hit result that can disagree with the sent rotation.
            bhr = airPlaceTarget
                    ? new BlockHitResult(currentAimPoint, currentblock.facing(), currentblock.position(), false)
                    : getRotationHitResult();
            if (bhr == null || !bhr.getBlockPos().equals(currentblock.position())
                    || bhr.getSide() != currentblock.facing()) {
                postPlace(prevItem);
                restoreAngles();
                restoreSilentRotation();
                return;
            }

            boolean sneak = InteractionUtility.needSneak(mc.world.getBlockState(bhr.getBlockPos()).getBlock()) && !mc.player.isSneaking();

            if (sneak)
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY));

            // Silent switching changes only the server-side selected slot.
            // Use an explicit interaction packet in that mode so client-side
            // prediction cannot read the still-selected local hotbar stack.
            if (placeMode.getValue() == InteractionUtility.PlaceMode.Packet
                    || autoSwitch.is(Switch.Silent) || timing.is(Timing.Sequential)) {
                boolean finalIsOffhand = prevItem == -2;
                sendSequencedPacket(id -> new PlayerInteractBlockC2SPacket(finalIsOffhand ? Hand.OFF_HAND : Hand.MAIN_HAND, bhr, id));
            } else
                mc.interactionManager.interactBlock(mc.player, prevItem == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND, bhr);

            mc.player.networkHandler.sendPacket(new HandSwingC2SPacket(prevItem == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND));

            // Tower/Telly motion is tied to a real placement attempt, not merely
            // to finding a candidate support block.
            applyTowerMotion();
            prevY = currentblock.position().getY();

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
                if (isVisiblePlacementPoint(point)) candidates.add(point);
            }
        }
        if (candidates.isEmpty()) return null;

        Vec3d center = candidates.stream().min((a, b) ->
                Double.compare(a.squaredDistanceTo(pos.toCenterPos()), b.squaredDistanceTo(pos.toCenterPos()))).orElse(null);
        if (rotationMode.is(RotationMode.Center)) return center;
        if (rotationMode.is(RotationMode.Random))
            return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        if (rotationMode.is(RotationMode.EdgePoint))
            return candidates.stream().max((a, b) ->
                    Double.compare(a.squaredDistanceTo(mc.player.getPos()), b.squaredDistanceTo(mc.player.getPos()))).orElse(center);

        Vec3d best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Vec3d point : candidates) {
            float[] angle = InteractionUtility.calculateAngle(eye, point);
            double yaw = Math.abs(MathHelper.wrapDegrees(angle[0] - mc.player.getYaw()));
            double pitch = Math.abs(MathHelper.wrapDegrees(angle[1] - mc.player.getPitch()));
            double score = yaw + pitch;
            if (rotationMode.is(RotationMode.Stabilized)) score += point.squaredDistanceTo(eye) * 0.0001;
            if (score < bestScore) {
                bestScore = score;
                best = point;
            }
        }
        return best;
    }

    /**
     * Ray-traces along the player's active rotation and returns the real
     * collision hit. Placement is only allowed when this is the planned face.
     */
    private BlockHitResult getRotationHitResult() {
        float yaw = silentRotationPending ? silentTargetYaw : mc.player.getYaw();
        float pitch = silentRotationPending ? silentTargetPitch : mc.player.getPitch();
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        Vec3d direction = new Vec3d(-Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad), Math.cos(yawRad) * cosPitch);
        Vec3d eye = InteractionUtility.getEyesPos(mc.player);
        Vec3d end = eye.add(direction.multiply(5.0));
        HitResult result = mc.world.raycast(new RaycastContext(
                eye, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (result instanceof BlockHitResult blockHit) {
            if (blockHit.getBlockPos().equals(currentblock.position())
                    && blockHit.getSide() == currentblock.facing()) {
                return blockHit;
            }
            // A different block is genuinely obstructing the planned support.
            return null;
        }

        // The target face and hit vector were already selected from the support
        // block's outline shape. Use that exact face hit when float rounding
        // makes the long ray miss at its endpoint.
        return new BlockHitResult(currentAimPoint, currentblock.facing(), currentblock.position(), false);
    }

    private boolean isVisiblePlacementPoint(Vec3d point) {
        if (currentblock == null) return false;
        Vec3d beyondFace = point.add(new Vec3d(currentblock.facing().getUnitVector()).multiply(0.02));
        BlockHitResult ray = mc.world.raycast(new RaycastContext(
                InteractionUtility.getEyesPos(mc.player), beyondFace,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return ray.getType() == HitResult.Type.BLOCK
                && ray.getBlockPos().equals(currentblock.position())
                && ray.getSide() == currentblock.facing();
    }

    private void applyTowerMotion() {
        if (!mc.options.jumpKey.isPressed()) {
            timer.reset();
            return;
        }

        // CatLean Telly is opt-in. It never initiates a jump by itself:
        // the player must hold jump and be moving.
        if (telly.getValue() && MovementUtility.isMoving()) {
            Vec3d velocity = mc.player.getVelocity();
            double height = mc.player.getY() - Math.floor(mc.player.getY());
            if (mc.player.isOnGround()) {
                mc.player.setVelocity(velocity.x, 0.42, velocity.z);
            } else if (height >= 0.78 && velocity.y < 0.1) {
                mc.player.setVelocity(velocity.x, -0.28, velocity.z);
            }
            return;
        }

        if (towerMode.is(TowerMode.Motion)) {
            Vec3d velocity = mc.player.getVelocity();
            double height = mc.player.getY() - Math.floor(mc.player.getY());
            if (mc.player.isOnGround() || (height >= towerTriggerHeight.getValue() && velocity.y < 0.1)) {
                mc.player.setVelocity(velocity.x * towerSlow.getValue(), towerMotion.getValue(),
                        velocity.z * towerSlow.getValue());
            }
        } else if (towerMode.is(TowerMode.Pulldown)
                && mc.player.getVelocity().y > towerPulldownTrigger.getValue() && !mc.player.isOnGround()) {
            mc.player.setVelocity(mc.player.getVelocity().x, -1.0, mc.player.getVelocity().z);
        } else if (towerMode.is(TowerMode.None) && tower.getValue() && !MovementUtility.isMoving()) {
            mc.player.setVelocity(0.0, 0.42, 0.0);
            if (timer.passedMs(1500)) {
                mc.player.setVelocity(mc.player.getVelocity().x, -0.28, mc.player.getVelocity().z);
                timer.reset();
            }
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
            BlockPosWithFacing support = checkNearBlocks(blockPos.add(offset));
            if (support != null) return support;
        }
        return null;
    }

    private int prePlace(boolean swap) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null)
            return -1;

        if (mc.player.getOffHandStack().getItem() instanceof BlockItem bi
                && ScaffoldBlockItemSelection.isValid(mc.player.getOffHandStack()))
            return -2;

        if (ScaffoldBlockItemSelection.isValid(mc.player.getMainHandStack()))
            return mc.player.getInventory().selectedSlot;

        int prevSlot = mc.player.getInventory().selectedSlot;

        SearchInvResult hotbarResult = InventoryUtility.findInHotBar(ScaffoldBlockItemSelection::isValid);
        SearchInvResult invResult = InventoryUtility.findInInventory(ScaffoldBlockItemSelection::isValid);

        // Do not continue into placement with an arbitrary held item. The old
        // implementation returned the selected slot even when no block existed.
        if (!hotbarResult.found() && !invResult.found()) return -1;
        if (swap && autoSwitch.is(Switch.None)) return -1;

        if (swap)
            switch (autoSwitch.getValue()) {
                case Inventory -> {
                    if (invResult.found()) {
                        prevSlot = invResult.slot();
                        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, prevSlot, mc.player.getInventory().selectedSlot, SlotActionType.SWAP, mc.player);
                        sendPacket(new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
                    }
                }
                case Normal -> {
                    if (hotbarResult.found()) hotbarResult.switchTo();
                    else return -1;
                }
                case Silent -> {
                    if (hotbarResult.found()) InventoryUtility.switchToSilent(hotbarResult.slot());
                    else return -1;
                }
                case None -> {
                    if (!hotbarResult.found()) return -1;
                }
            }

        return prevSlot;
    }

    private void postPlace(int prevSlot) {
        if (prevSlot == -1 || prevSlot == -2)
            return;

        switch (autoSwitch.getValue()) {
            case Inventory -> {
                mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, prevSlot, mc.player.getInventory().selectedSlot, SlotActionType.SWAP, mc.player);
                sendPacket(new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
            }
            case Silent -> InventoryUtility.switchToSilent(prevSlot);
        }
    }

    private boolean isOffsetBBEmpty(double x, double z) {
        return !mc.world.getBlockCollisions(mc.player, mc.player.getBoundingBox().expand(-0.1, 0, -0.1).offset(x, -2, z)).iterator().hasNext();
    }
}
