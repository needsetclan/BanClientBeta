/*
 * This file is part of BanClient Beta and is derived from the Scaffold design
 * and feature architecture of LiquidBounce (https://github.com/CCBlueX/LiquidBounce).
 *
 * Copyright (c) 2015 - 2026 CCBlueX and contributors.
 * BanClient Beta Java adaptation.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import thunder.hack.ThunderHack;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.ItemEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Box;
import net.minecraft.world.RaycastContext;
import thunder.hack.events.impl.EventMove;
import thunder.hack.events.impl.EventPlayerJump;
import thunder.hack.events.impl.EventKeyboardInput;
import thunder.hack.events.impl.EventPostSync;
import thunder.hack.events.impl.PacketEvent;
import thunder.hack.events.impl.EventSync;
import thunder.hack.events.impl.EventTick;
import thunder.hack.features.modules.Module;
import thunder.hack.core.manager.client.ModuleManager;
import thunder.hack.features.modules.client.HudEditor;
import thunder.hack.setting.Setting;
import thunder.hack.setting.impl.ColorSetting;
import thunder.hack.setting.impl.SettingGroup;
import thunder.hack.utility.player.InteractionUtility;
import thunder.hack.injection.accesors.IPlayerMoveC2SPacket;
import thunder.hack.utility.player.InventoryUtility;
import thunder.hack.utility.player.MovementUtility;
import thunder.hack.utility.player.SearchInvResult;
import thunder.hack.utility.render.BlockAnimationUtility;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ThreadLocalRandom;

import static thunder.hack.utility.player.InteractionUtility.BlockPosWithFacing;

public class ScaffoldLiq extends Module {
    private final Setting<Technique> technique = new Setting<>("Technique", Technique.Normal);
    private final Setting<Integer> delay = new Setting<>("Delay", 0, 0, 40);
    private final Setting<Float> timer = new Setting<>("Timer", 1.0f, 0.01f, 10.0f);
    private final Setting<Boolean> autoSpeed = new Setting<>("AutoSpeed", false);
    private final Setting<Boolean> randomDelay = new Setting<>("RandomDelay", false);
    private final Setting<Boolean> blink = new Setting<>("Blink", false);
    private final Setting<Integer> blinkTimeMin = new Setting<>("BlinkTimeMin", 50, 0, 3000, v -> blink.getValue());
    private final Setting<Integer> blinkTimeMax = new Setting<>("BlinkTimeMax", 250, 0, 3000, v -> blink.getValue());
    private final Setting<Boolean> blinkFlushOnPlace = new Setting<>("BlinkFlushOnPlace", true, v -> blink.getValue());
    private final Setting<Boolean> blinkFlushOnTower = new Setting<>("BlinkFlushOnTower", true, v -> blink.getValue());
    private final Setting<Boolean> blinkFlushOnSneak = new Setting<>("BlinkFlushOnSneak", false, v -> blink.getValue());
    private final Setting<Boolean> blinkFlushOnNotSneak = new Setting<>("BlinkFlushOnNotSneak", false, v -> blink.getValue());
    private final Setting<Boolean> blinkFlushOnGround = new Setting<>("BlinkFlushOnGround", false, v -> blink.getValue());
    private final Setting<Boolean> blinkFlushInAir = new Setting<>("BlinkFlushInAir", false, v -> blink.getValue());
    private final Setting<Integer> delayMax = new Setting<>("DelayMax", 2, 0, 40, v -> randomDelay.getValue());
    private final Setting<Float> minDist = new Setting<>("MinDist", 0.0f, 0.0f, 0.25f);
    private final Setting<Integer> expandLength = new Setting<>("Length", 4, 1, 10, v -> technique.is(Technique.Expand));
    private final Setting<Integer> clutchPredictionTicks = new Setting<>("ClutchPredictionTicks", 20, 1, 60, v -> technique.is(Technique.Clutch));
    private final Setting<RotationMode> rotationMode = new Setting<>("RotationMode", RotationMode.Stabilized, v -> technique.is(Technique.Normal));
    private final Setting<SameYMode> sameYMode = new Setting<>("SameY", SameYMode.Off);
    private final Setting<RotationTiming> rotationTiming = new Setting<>("RotationTiming", RotationTiming.Normal);
    private final Setting<TowerMode> towerMode = new Setting<>("TowerMode", TowerMode.None);
    private final Setting<Float> towerMotion = new Setting<>("TowerMotion", 0.42f, 0.0f, 1.0f, v -> towerMode.is(TowerMode.Motion));
    private final Setting<Float> towerTriggerHeight = new Setting<>("TowerTriggerHeight", 0.78f, 0.76f, 1.0f, v -> towerMode.is(TowerMode.Motion));
    private final Setting<Float> towerSlow = new Setting<>("TowerSlow", 1.0f, 0.0f, 3.0f, v -> towerMode.is(TowerMode.Motion));
    private final Setting<Float> towerPulldownTrigger = new Setting<>("TowerPulldownTrigger", 0.1f, 0.0f, 0.2f, v -> towerMode.is(TowerMode.Pulldown));
    private final Setting<Float> towerHypixelBounce = new Setting<>("TowerHypixelBounce", 0.42f, 0.1f, 0.8f, v -> towerMode.is(TowerMode.Hypixel));
    private final Setting<Float> towerHypixelDrop = new Setting<>("TowerHypixelDrop", -0.38f, -0.8f, -0.05f, v -> towerMode.is(TowerMode.Hypixel));
    private final Setting<Float> towerKarhuTimer = new Setting<>("TowerKarhuTimer", 5.0f, 0.1f, 10.0f, v -> towerMode.is(TowerMode.Karhu));
    private final Setting<Float> towerKarhuTrigger = new Setting<>("TowerKarhuTrigger", 0.06f, 0.0f, 0.2f, v -> towerMode.is(TowerMode.Karhu));
    private final Setting<Boolean> towerKarhuPulldown = new Setting<>("TowerKarhuPulldown", true, v -> towerMode.is(TowerMode.Karhu));
    private final Setting<Boolean> prediction = new Setting<>("Prediction", true);
    private final Setting<Float> predictionBootstrapBackoff = new Setting<>("PredictionBootstrapBackoff", 0.2f, 0.0f, 0.4f, v -> prediction.getValue());
    private final Setting<Float> predictionCutoffDistance = new Setting<>("PredictionCutoffDistance", 0.05f, 0.0f, 0.3f, v -> prediction.getValue());
    private final Setting<Integer> predictionWarmupPlacements = new Setting<>("PredictionWarmupPlacements", 2, 0, 4, v -> prediction.getValue());
    private final Setting<Boolean> autoBlock = new Setting<>("AutoBlock", true);
    private final Setting<Boolean> alwaysHoldBlock = new Setting<>("Always", false, v -> autoBlock.getValue());
    private final Setting<Integer> doNotUseBelowCount = new Setting<>("DoNotUseBelowCount", 1, 0, 64, v -> autoBlock.getValue());
    private final Setting<Boolean> rotate = new Setting<>("Rotate", true);
    private final Setting<Boolean> safewalk = new Setting<>("SafeWalk", false);
    private final Setting<Boolean> eagle = new Setting<>("Eagle", false);
    private final Setting<Integer> eagleBlocksToEagle = new Setting<>("BlocksToEagle", 0, 0, 10,
            v -> eagle.getValue());
    private final Setting<Boolean> eagleOnlyOnGround = new Setting<>("EagleOnlyOnGround", true,
            v -> eagle.getValue());
    private final Setting<Boolean> requiresSight = new Setting<>("RequiresSight", false, v -> technique.is(Technique.Normal));
    private final Setting<InteractionUtility.PlaceMode> placeMode = new Setting<>("PlaceMode", InteractionUtility.PlaceMode.Normal);
    private final Setting<Switch> autoSwitch = new Setting<>("Switch", Switch.Silent);
    private final Setting<Integer> slotResetDelay = new Setting<>("SlotResetDelay", 5, 0, 40,
            v -> autoBlock.getValue() && autoSwitch.is(Switch.Silent));
    private final Setting<Boolean> telly = new Setting<>("Telly", false, v -> technique.is(Technique.Normal));
    private final Setting<TellyResetMode> tellyResetMode = new Setting<>("TellyResetMode", TellyResetMode.Reset,
            v -> telly.getValue() && technique.is(Technique.Normal));
    private final Setting<Integer> tellyStraightTicks = new Setting<>("TellyStraightTicks", 0, 0, 5,
            v -> telly.getValue() && technique.is(Technique.Normal));
    private final Setting<Boolean> tellyAimOnTower = new Setting<>("TellyAimOnTower", true,
            v -> telly.getValue() && technique.is(Technique.Normal));
    private final Setting<Integer> tellyJumpTicks = new Setting<>("TellyJumpTicks", 0, 0, 10, v -> telly.getValue() && technique.is(Technique.Normal));
    private final Setting<Integer> tellyJumpTicksMax = new Setting<>("TellyJumpTicksMax", 0, 0, 10,
            v -> telly.getValue() && technique.is(Technique.Normal));
    private final Setting<Boolean> acceleration = new Setting<>("Acceleration", false);
    private final Setting<Float> speedMultiplier = new Setting<>("SpeedMultiplier", 0.6f, 0.1f, 3.0f, v -> acceleration.getValue());
    private final Setting<Boolean> accelerationOnlyGround = new Setting<>("AccelerationOnlyOnGround", false, v -> acceleration.getValue());
    private final Setting<Boolean> strafe = new Setting<>("Strafe", false);
    private final Setting<Float> strafeSpeed = new Setting<>("StrafeSpeed", 0.247f, 0.0f, 0.5f, v -> strafe.getValue());
    private final Setting<Boolean> strafeOnlyGround = new Setting<>("StrafeOnlyOnGround", false, v -> strafe.getValue());
    private final Setting<Boolean> strafeHypixel = new Setting<>("Hypixel", false, v -> strafe.getValue());
    private final Setting<Boolean> speedLimiter = new Setting<>("SpeedLimiter", false);
    private final Setting<Float> speedLimit = new Setting<>("SpeedLimit", 0.11f, 0.01f, 0.4f, v -> speedLimiter.getValue());
    private final Setting<Boolean> ledge = new Setting<>("Ledge", true);
    private final Setting<SprintMode> clientSprint = new Setting<>("ClientSprint", SprintMode.DoNotChange);
    private final Setting<SprintMode> serverSprint = new Setting<>("ServerSprint", SprintMode.DoNotChange);
    private final Setting<Boolean> strafeOnJump = new Setting<>("StrafeOnJump", false);
    private final Setting<Float> straightJumpSpeed = new Setting<>("StraightJumpSpeed", 0.48f, 0.1f, 1.0f,
            v -> strafeOnJump.getValue());
    private final Setting<Float> straightJumpSpeedMax = new Setting<>("StraightJumpSpeedMax", 0.49f, 0.1f, 1.0f,
            v -> strafeOnJump.getValue());
    private final Setting<Float> diagonalJumpSpeed = new Setting<>("DiagonalJumpSpeed", 0.48f, 0.1f, 1.0f,
            v -> strafeOnJump.getValue());
    private final Setting<Float> diagonalJumpSpeedMax = new Setting<>("DiagonalJumpSpeedMax", 0.49f, 0.1f, 1.0f,
            v -> strafeOnJump.getValue());
    // Normal-technique extensions mirrored from LiquidBounce.
    private final Setting<Boolean> down = new Setting<>("Down", false, v -> technique.is(Technique.Normal));
    private final Setting<Boolean> ceiling = new Setting<>("Ceiling", false, v -> technique.is(Technique.Normal));
    private final Setting<Boolean> headHitter = new Setting<>("HeadHitter", false, v -> technique.is(Technique.Normal));
    private final Setting<Integer> headHitterJumpDelay = new Setting<>("HeadHitterJumpDelay", 0, 0, 20,
            v -> headHitter.getValue() && technique.is(Technique.Normal));
    private final Setting<Integer> headHitterJumpDelayMax = new Setting<>("HeadHitterJumpDelayMax", 0, 0, 20,
            v -> headHitter.getValue() && technique.is(Technique.Normal));
    private final Setting<Float> edgeDistance = new Setting<>("EdgeDistance", 0.05f, 0.01f, 0.05f, v -> eagle.getValue());
    private final Setting<Float> ledgeEdgeDistance = new Setting<>("LedgeEdgeDistance", 0.1f, 0.01f, 0.3f,
            v -> ledge.getValue());
    private final Setting<Float> breezilyEdgeDistance = new Setting<>("BreezilyEdgeDistance", 0.45f, 0.25f, 0.5f, v -> technique.is(Technique.Breezily));
    private final Setting<Float> breezilyEdgeDistanceMax = new Setting<>("BreezilyEdgeDistanceMax", 0.5f, 0.25f, 0.5f, v -> technique.is(Technique.Breezily));
    private final Setting<GodBridgeMode> godBridgeMode = new Setting<>("GodBridgeMode", GodBridgeMode.Jump, v -> technique.is(Technique.GodBridge));
    private final Setting<Integer> forceSneakBelowCount = new Setting<>("ForceSneakBelowCount", 3, 0, 10, v -> technique.is(Technique.GodBridge));
    private final Setting<Integer> godBridgeSneakTime = new Setting<>("SneakTime", 1, 1, 10,
            v -> technique.is(Technique.GodBridge)
                    && (godBridgeMode.is(GodBridgeMode.Sneak) || godBridgeMode.is(GodBridgeMode.Random)));
    private final Setting<SettingGroup> renderCategory = new Setting<>("Render", new SettingGroup(false, 0));
    private final Setting<Boolean> render = new Setting<>("Render", true).addToGroup(renderCategory);
    private final Setting<BlockAnimationUtility.BlockRenderMode> renderMode = new Setting<>("RenderMode", BlockAnimationUtility.BlockRenderMode.All).addToGroup(renderCategory);
    private final Setting<BlockAnimationUtility.BlockAnimationMode> animationMode = new Setting<>("AnimationMode", BlockAnimationUtility.BlockAnimationMode.Fade).addToGroup(renderCategory);
    private final Setting<ColorSetting> renderFillColor = new Setting<>("RenderFillColor", new ColorSetting(HudEditor.getColor(0))).addToGroup(renderCategory);
    private final Setting<ColorSetting> renderLineColor = new Setting<>("RenderLineColor", new ColorSetting(HudEditor.getColor(0))).addToGroup(renderCategory);
    private final Setting<Integer> renderLineWidth = new Setting<>("RenderLineWidth", 2, 1, 5).addToGroup(renderCategory);

    private enum Technique { Normal, Expand, GodBridge, Breezily, Clutch }
    private enum RotationMode { Center, Random, Stabilized, NearestRotation, ReverseYaw, DiagonalYaw, AngleYaw, EdgePoint }
    private enum SameYMode { Off, On, JumpKey, Falling }
    private enum RotationTiming { Normal, OnTick, OnTickSnap }
    private enum GodBridgeMode { Jump, Sneak, StopInput, Backwards, Random }
    private enum TowerMode { None, Motion, Pulldown, Karhu, Vulcan, Hypixel }
    private enum Switch { Normal, Silent, Inventory, None }
    private enum SprintMode { DoNotChange, ForceSprint, ForceNoSprint, NoSprintOnPlace, NoSprintOnGround }
    private enum TellyResetMode { Reset, Reverse }

    private BlockPosWithFacing currentblock;
    private BlockPos currentPlacementPos;
    private Vec3d currentAimPoint;
    private int placementY;
    private int placementCooldown;
    private BlockPos pendingPlacement;
    private int pendingPlacementTicks;
    private ScaffoldMovementPlanner.MovementLine pendingMovementLine;
    private Vec3d pendingFallOffPoint;
    private Vec3d pendingPlayerPosition;
    private int placementSlot = -1;
    private int pendingSlotRestore = -1;
    private int pendingSlotRestoreTicks;
    private int groundedTellyTicks;
    private int tellyAirTicks;
    private int currentTellyJumpTicks;
    private int headHitterCooldown;
    private int strafeMoveTicks;
    private boolean silentRotationPending;
    private boolean visibleRotationApplied;
    private float silentOriginalYaw;
    private float silentOriginalPitch;
    private float silentTargetYaw;
    private float silentTargetPitch;
    private boolean eagleSneaking;
    private int eaglePlacedBlocks;
    private boolean wasEagleEnabled;
    private boolean godBridgeSneaking;
    private int godBridgeSneakTicks;
    private float lastBreezilySideways;
    private long lastBreezilyAirTime;
    private double currentBreezilyEdgeDistance = 0.45;
    private boolean godBridgeOnRightSide;
    private double towerJumpOffY = Double.NaN;
    private boolean towerPulldownTriggered;
    private boolean placedLastTick;
    private boolean serverSprinting;
    private boolean initialClientSprinting;
    private boolean initialServerSprinting;
    private boolean wasOnGround;
    private final Queue<Packet<?>> blinkPackets = new LinkedList<>();
    private long blinkLastFlush;
    private long blinkPulseTime;
    private boolean blinkFlushing;
    private float previousTickTimer = 1.0f;
    private boolean scaffoldOwnsTimer;
    private float previousKarhuTimer = 1.0f;
    private boolean karhuTimerApplied;
    private boolean enabledSpeedByScaffold;

    public ScaffoldLiq() {
        super("ScaffoldLiq", Category.MOVEMENT);
    }

    @Override
    public void onEnable() {
        placementY = mc.player == null ? 0 : BlockPos.ofFloored(mc.player.getX(), mc.player.getY(), mc.player.getZ()).getY() - 1;
        placedLastTick = false;
        serverSprinting = mc.player != null && mc.player.isSprinting();
        initialClientSprinting = serverSprinting;
        initialServerSprinting = serverSprinting;
        wasOnGround = mc.player != null && mc.player.isOnGround();
        placementCooldown = 0;
        pendingPlacement = null;
        pendingPlacementTicks = 0;
        pendingMovementLine = null;
        pendingFallOffPoint = null;
        pendingPlayerPosition = null;
        groundedTellyTicks = 0;
        tellyAirTicks = 0;
        currentTellyJumpTicks = randomIntBetween(tellyJumpTicks.getValue(), tellyJumpTicksMax.getValue());
        headHitterCooldown = 0;
        strafeMoveTicks = 0;
        eagleSneaking = false;
        eaglePlacedBlocks = 0;
        godBridgeSneaking = false;
        godBridgeSneakTicks = 0;
        lastBreezilySideways = 0.0f;
        lastBreezilyAirTime = 0L;
        currentBreezilyEdgeDistance = breezilyEdgeDistance.getValue();
        godBridgeOnRightSide = false;
        towerJumpOffY = Double.NaN;
        towerPulldownTriggered = false;
        blinkPackets.clear();
        blinkLastFlush = System.currentTimeMillis();
        blinkPulseTime = randomBlinkTime();
        blinkFlushing = false;
        previousTickTimer = ThunderHack.TICK_TIMER;
        scaffoldOwnsTimer = false;
        previousKarhuTimer = ThunderHack.TICK_TIMER;
        karhuTimerApplied = false;
        enabledSpeedByScaffold = false;
        updateAutoSpeed();
        ScaffoldMovementPlanner.reset();
    }

    @EventHandler
    public void onPacketSend(PacketEvent.Send event) {
        if (blinkFlushing) return;
        // Blink is a sub-feature and can be toggled while Scaffold remains enabled.
        // Never leave movement packets stranded in the queue when it is switched off.
        if (!blink.getValue()) {
            flushBlinkPackets();
            return;
        }
        if (fullNullCheck()) {
            blinkPackets.clear();
            return;
        }
        Packet<?> packet = event.getPacket();
        // Vulcan 2.8.8 applies a small stationary X/Z offset to movement packets.
        if (towerMode.is(TowerMode.Vulcan) && !MovementUtility.isMoving()
                && mc.player.age % 2 == 0 && packet instanceof PlayerMoveC2SPacket) {
            IPlayerMoveC2SPacket movementPacket = (IPlayerMoveC2SPacket) packet;
            movementPacket.setX(movementPacket.getX() + 0.1);
            movementPacket.setZ(movementPacket.getZ() + 0.1);
        }
        // Blink may delay movement packets, but must never hold up inventory,
        // screen, keep-alive, sprint/sneak or interaction traffic. Flush the
        // movement backlog before any non-movement packet to preserve ordering.
        if (!(packet instanceof PlayerMoveC2SPacket)) {
            flushBlinkPackets();
            blinkLastFlush = System.currentTimeMillis();
            blinkPulseTime = randomBlinkTime();
            return;
        }

        boolean flush = System.currentTimeMillis() - blinkLastFlush >= blinkPulseTime
                || (blinkFlushOnTower.getValue() && !towerMode.is(TowerMode.None)
                        && mc.options.jumpKey.isPressed() && countAvailableBlocks() > 0)
                || (blinkFlushOnSneak.getValue() && mc.player.isSneaking())
                || (blinkFlushOnNotSneak.getValue() && !mc.player.isSneaking())
                || (blinkFlushOnGround.getValue() && mc.player.isOnGround())
                || (blinkFlushInAir.getValue() && !mc.player.isOnGround());
        if (flush) {
            flushBlinkPackets();
            blinkLastFlush = System.currentTimeMillis();
            blinkPulseTime = randomBlinkTime();
            return;
        }

        // Keep vanilla movement flowing on ground; Blink only buffers airborne movement.
        if (mc.player.isOnGround()) return;

        event.cancel();
        blinkPackets.add(packet);
    }

    private long randomBlinkTime() {
        int min = Math.min(blinkTimeMin.getValue(), blinkTimeMax.getValue());
        int max = Math.max(blinkTimeMin.getValue(), blinkTimeMax.getValue());
        return ThreadLocalRandom.current().nextLong(min, (long) max + 1L);
    }

    private void flushBlinkPackets() {
        if (blinkPackets.isEmpty() || mc.player == null || mc.player.networkHandler == null) return;
        blinkFlushing = true;
        try {
            while (!blinkPackets.isEmpty()) {
                mc.player.networkHandler.sendPacket(blinkPackets.poll());
            }
        } finally {
            blinkFlushing = false;
        }
    }

    @EventHandler
    public void onKeyboardInput(EventKeyboardInput event) {
        // Down is activated by the physical sneak key, but vanilla sneak input
        // clamps movement at ledges. Disable only the movement sneak flag while
        // the lower support block makes a Down step possible.
        if (mc.player == null) return;
        if (isDownActive() && shouldFallOffDownBlock()) {
            event.setSneaking(false);
        } else if (eagleSneaking || godBridgeSneaking) {
            // Keep local movement collision behavior in sync with the automatic
            // server-side sneak pulses used by Eagle and GodBridge.
            event.setSneaking(true);
        }
    }

    @EventHandler
    public void onPlayerJump(EventPlayerJump event) {
        if (!event.isPre() || mc.player == null) return;
        if (towerMode.is(TowerMode.Motion)) {
            // Capture the exact take-off Y like LiquidBounce's PlayerJumpEvent handler.
            towerJumpOffY = mc.player.getY();
        }
        if (telly.getValue() && technique.is(Technique.Normal)) {
            // Reset the Telly cadence for manual jumps as well as Telly-triggered ones.
            groundedTellyTicks = 0;
            currentTellyJumpTicks = randomIntBetween(tellyJumpTicks.getValue(), tellyJumpTicksMax.getValue());
        }
    }

    @EventHandler
    public void onMove(EventMove event) {
        if (fullNullCheck()) return;

        double x = event.getX();
        double y = event.getY();
        double z = event.getZ();
        boolean modified = false;

        if (technique.is(Technique.GodBridge) && MovementUtility.isMoving()
                && ledge.getValue() && !mc.options.sneakKey.isPressed() && currentblock != null
                && currentPlacementPos != null && isApproachingUnsupportedEdge(x, z)) {
            // LiquidBounce only invokes a ledge action when a target exists but
            // the rotation will not hit that target from the next-tick position.
            // A missing target is a placement-planning failure, not a ledge event.
            float checkYaw = rotate.getValue() ? silentTargetYaw : mc.player.getYaw();
            float checkPitch = rotate.getValue() ? silentTargetPitch : mc.player.getPitch();
            double yawRadians = Math.toRadians(checkYaw);
            double pitchRadians = Math.toRadians(checkPitch);
            Vec3d nextEye = new Vec3d(mc.player.getX() + x,
                    mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()),
                    mc.player.getZ() + z);
            Vec3d look = new Vec3d(-Math.sin(yawRadians) * Math.cos(pitchRadians),
                    -Math.sin(pitchRadians), Math.cos(yawRadians) * Math.cos(pitchRadians));
            BlockHitResult nextHit = mc.world.raycast(new RaycastContext(nextEye,
                    nextEye.add(look.multiply(mc.player.getBlockInteractionRange())),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            boolean validNextClick = nextHit.getType() == HitResult.Type.BLOCK
                    && nextHit.getBlockPos().equals(currentblock.position())
                    && nextHit.getSide() == currentblock.facing();

            if (!validNextClick) {
                boolean forceSneak = countAvailableBlocks() < forceSneakBelowCount.getValue();
                GodBridgeMode action = forceSneak ? GodBridgeMode.Sneak : godBridgeMode.getValue();
                if (action == GodBridgeMode.Random) {
                    GodBridgeMode[] modes = {GodBridgeMode.Jump, GodBridgeMode.Sneak,
                            GodBridgeMode.StopInput, GodBridgeMode.Backwards};
                    action = modes[randomIntBetween(0, modes.length - 1)];
                }
                switch (action) {
                    case Jump -> {
                        if (mc.player.isOnGround() && !mc.player.isSneaking()) mc.player.jump();
                    }
                    case Sneak -> {
                        if (!mc.options.sneakKey.isPressed()) {
                            if (!mc.player.isSneaking() && !eagleSneaking && !godBridgeSneaking) {
                                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                                        mc.player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY));
                            }
                            godBridgeSneaking = true;
                        }
                        godBridgeSneakTicks = Math.max(godBridgeSneakTicks, godBridgeSneakTime.getValue());
                    }
                    case StopInput -> {
                        x = 0.0;
                        z = 0.0;
                        modified = true;
                    }
                    case Backwards -> {
                        x = -x;
                        z = -z;
                        modified = true;
                    }
                }
            }
        }

        BlockPos breezilyBelow = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() - 1.0,
                mc.player.getZ());
        boolean breezilyOverAir = mc.world.getBlockState(breezilyBelow).isAir();
        if (breezilyOverAir) lastBreezilyAirTime = System.currentTimeMillis();
        boolean breezilyRecentlyOffBlock = breezilyOverAir
                || System.currentTimeMillis() - lastBreezilyAirTime <= 500L;
        if (technique.is(Technique.Breezily) && mc.options.forwardKey.isPressed()
                && MovementUtility.isMoving() && !mc.player.isSneaking() && breezilyRecentlyOffBlock) {
            double yaw = Math.toRadians(mc.player.getYaw());
            double modX = mc.player.getX() - Math.floor(mc.player.getX());
            double modZ = mc.player.getZ() - Math.floor(mc.player.getZ());
            double edge = currentBreezilyEdgeDistance;
            double sideways = 0.0;
            int cardinal = Math.floorMod(Math.round(mc.player.getYaw() / 90.0f), 4);
            switch (cardinal) {
                case 0 -> { if (modX > 1.0 - edge) sideways = 1.0; else if (modX < edge) sideways = -1.0; }
                case 1 -> { if (modZ > 1.0 - edge) sideways = 1.0; else if (modZ < edge) sideways = -1.0; }
                case 2 -> { if (modX > 1.0 - edge) sideways = -1.0; else if (modX < edge) sideways = 1.0; }
                case 3 -> { if (modZ > 1.0 - edge) sideways = -1.0; else if (modZ < edge) sideways = 1.0; }
            }
            if (sideways != 0.0 && sideways != lastBreezilySideways) {
                lastBreezilySideways = (float) sideways;
                double minEdge = Math.min(breezilyEdgeDistance.getValue(), breezilyEdgeDistanceMax.getValue());
                double maxEdge = Math.max(breezilyEdgeDistance.getValue(), breezilyEdgeDistanceMax.getValue());
                currentBreezilyEdgeDistance = ThreadLocalRandom.current().nextDouble(minEdge, maxEdge + 1.0E-6);
            }
            double originalBreezilyX = x;
            double originalBreezilyZ = z;
            double horizontalSpeed = Math.sqrt(x * x + z * z);
            double forwardX = -Math.sin(yaw);
            double forwardZ = Math.cos(yaw);
            double rightX = Math.cos(yaw);
            double rightZ = -Math.sin(yaw);
            double forwardSpeed = x * forwardX + z * forwardZ;
            if (horizontalSpeed > 1.0E-8 && forwardSpeed > 1.0E-8) {
                // MovementInputEvent in this client is represented as a motion
                // vector. Rebuild the same forward + left/right input that
                // LiquidBounce injects, then normalize to vanilla horizontal speed.
                double adjustedX = forwardX * forwardSpeed
                        + rightX * forwardSpeed * lastBreezilySideways;
                double adjustedZ = forwardZ * forwardSpeed
                        + rightZ * forwardSpeed * lastBreezilySideways;
                double adjustedLength = Math.sqrt(adjustedX * adjustedX + adjustedZ * adjustedZ);
                if (adjustedLength > 1.0E-8) {
                    x = adjustedX * horizontalSpeed / adjustedLength;
                    z = adjustedZ * horizontalSpeed / adjustedLength;
                    modified |= Math.abs(x - originalBreezilyX) > 1.0E-8
                            || Math.abs(z - originalBreezilyZ) > 1.0E-8;
                }
            }
        }

        if (speedLimiter.getValue()) {
            double horizontal = Math.sqrt(x * x + z * z);
            if (horizontal > speedLimit.getValue()) {
                // LiquidBounce's SpeedLimiter suppresses movement input while
                // already above the configured horizontal speed threshold.
                x = 0.0;
                z = 0.0;
                modified = true;
            }
        }

        // RotationMode.Stabilized controls the aim point only. Do not project the
        // player's movement vector onto the planner line: a stale or imperfect
        // support reference can make that projection zero out valid input.
        if ((safewalk.getValue() || eagle.getValue()) && !shouldFallOffDownBlock()) {

            if (mc.player.isOnGround() && !mc.player.noClip) {
                double originalX = x;
                double originalZ = z;
                double increment = 0.05D;
                while (x != 0.0D && isOffsetBBEmpty(x, 0.0D)) {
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
                // Do not cancel vanilla movement when SafeWalk did not alter it.
                modified |= x != originalX || z != originalZ;
            }
        }

        if (modified) {
            event.setX(x);
            event.setY(y);
            event.setZ(z);
            event.cancel();
        }
    }

    @EventHandler
    public void onTick(EventTick e) {
        if (mc.player != null && mc.world != null && mc.player.isOnGround()) {
            placementY = BlockPos.ofFloored(mc.player.getX(), mc.player.getY(), mc.player.getZ()).getY() - 1;
        }
        confirmPendingPlacement();
        if (timer.getValue() != 1.0f) {
            if (!scaffoldOwnsTimer) {
                previousTickTimer = karhuTimerApplied ? previousKarhuTimer : ThunderHack.TICK_TIMER;
                scaffoldOwnsTimer = true;
            }
            ThunderHack.TICK_TIMER = timer.getValue();
        } else if (scaffoldOwnsTimer) {
            ThunderHack.TICK_TIMER = previousTickTimer;
            if (karhuTimerApplied) previousKarhuTimer = previousTickTimer;
            scaffoldOwnsTimer = false;
        }
        updateAutoSpeed();
        if (MovementUtility.isMoving()) strafeMoveTicks++;
        else strafeMoveTicks = 0;
        updateMovementFeatures();
        updateHeadHitter();
        updateJumpStrafe();
        updateSprintControl();
        wasOnGround = mc.player != null && mc.player.isOnGround();
        placedLastTick = false;
        updateTowerMotion();
        updateEagleAndLedge();
        if (godBridgeSneakTicks > 0 && --godBridgeSneakTicks == 0 && godBridgeSneaking) {
            // Eagle/Ledge may still own the server-side sneak state.
            if (!eagleSneaking && mc.player != null && mc.player.networkHandler != null
                    && !mc.options.sneakKey.isPressed()) {
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                        mc.player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));
            }
            godBridgeSneaking = false;
        }
        if (placementCooldown > 0) placementCooldown--;
        if (pendingSlotRestore >= 0 && pendingSlotRestoreTicks > 0 && --pendingSlotRestoreTicks == 0) {
            InventoryUtility.switchToSilent(pendingSlotRestore);
            pendingSlotRestore = -1;
        }
        
    }

    private void updateEagleAndLedge() {
        if (mc.player == null || mc.world == null) return;
        if (eagle.getValue() && !wasEagleEnabled) eaglePlacedBlocks = 0;
        if (!eagle.getValue()) eaglePlacedBlocks = 0;
        wasEagleEnabled = eagle.getValue();

        Vec3d velocity = mc.player.getVelocity();
        double moveX = velocity.x;
        double moveZ = velocity.z;
        double horizontalSpeed = Math.sqrt(moveX * moveX + moveZ * moveZ);
        if (horizontalSpeed < 1.0E-4 && MovementUtility.isMoving()) {
            double yaw = Math.toRadians(MovementUtility.getMoveDirection());
            moveX = -Math.sin(yaw);
            moveZ = Math.cos(yaw);
            horizontalSpeed = 1.0;
        }
        boolean eagleNearEdge = false;
        boolean checkAirborneEagle = eagle.getValue() && !eagleOnlyOnGround.getValue();
        if (horizontalSpeed > 1.0E-4 && eagle.getValue()
                && (mc.player.isOnGround() || checkAirborneEagle)) {
            double directionX = moveX / horizontalSpeed;
            double directionZ = moveZ / horizontalSpeed;
            eagleNearEdge = isOffsetBBEmpty(directionX * edgeDistance.getValue(),
                    directionZ * edgeDistance.getValue());
        }
        boolean shouldFallDown = shouldFallOffDownBlock();
        boolean shouldEagle = eagle.getValue() && eaglePlacedBlocks == 0
                && (!eagleOnlyOnGround.getValue() || mc.player.isOnGround())
                && !mc.player.getAbilities().flying && !shouldFallDown;
        // Ledge recovery belongs to GodBridge's target-aware ledge handler in
        // onMove. Applying a generic sneak whenever any technique has no target
        // freezes Normal/Expand/Breezily/Clutch at the platform edge.
        boolean shouldSneak = eagleNearEdge && shouldEagle;

        if (shouldSneak && !eagleSneaking && !mc.options.sneakKey.isPressed()) {
            // Share ownership with GodBridge instead of issuing competing press/release packets.
            if (!mc.player.isSneaking() && !godBridgeSneaking) {
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                        mc.player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY));
            }
            eagleSneaking = true;
        } else if (!shouldSneak && eagleSneaking) {
            if (!godBridgeSneaking && !mc.options.sneakKey.isPressed()) {
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                        mc.player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));
            }
            eagleSneaking = false;
        }
    }

    private void updateAutoSpeed() {
        if (autoSpeed.getValue()) {
            if (ModuleManager.speed.isDisabled()) {
                ModuleManager.speed.enable();
                enabledSpeedByScaffold = true;
            }
        } else if (enabledSpeedByScaffold) {
            if (ModuleManager.speed.isEnabled()) ModuleManager.speed.disable();
            enabledSpeedByScaffold = false;
        }
    }

    @Override
    public void onLogin() {
        if (mc.player == null || mc.world == null) return;
        placementY = BlockPos.ofFloored(mc.player.getX(), mc.player.getY(), mc.player.getZ()).getY() - 1;
        initialClientSprinting = mc.player.isSprinting();
        initialServerSprinting = initialClientSprinting;
        serverSprinting = initialServerSprinting;
        wasOnGround = mc.player.isOnGround();
        godBridgeOnRightSide = false;
        headHitterCooldown = 0;
        strafeMoveTicks = 0;
        groundedTellyTicks = 0;
        tellyAirTicks = 0;
        currentTellyJumpTicks = randomIntBetween(tellyJumpTicks.getValue(), tellyJumpTicksMax.getValue());
        lastBreezilyAirTime = 0L;
        currentBreezilyEdgeDistance = breezilyEdgeDistance.getValue();
        blinkLastFlush = System.currentTimeMillis();
        blinkPulseTime = randomBlinkTime();
        ScaffoldMovementPlanner.reset();
    }

    @Override
    public void onLogout() {
        if (enabledSpeedByScaffold && ModuleManager.speed.isEnabled()) {
            ModuleManager.speed.disable();
        }
        enabledSpeedByScaffold = false;
        restoreKarhuTimer();
        if (scaffoldOwnsTimer) {
            ThunderHack.TICK_TIMER = previousTickTimer;
            scaffoldOwnsTimer = false;
        }
        if (visibleRotationApplied && mc.player != null) {
            mc.player.setYaw(silentOriginalYaw);
            mc.player.setPitch(silentOriginalPitch);
        }
        if (mc.player != null && mc.player.isSprinting() != initialClientSprinting) {
            mc.player.setSprinting(initialClientSprinting);
        }
        serverSprinting = initialServerSprinting;
        silentRotationPending = false;
        visibleRotationApplied = false;
        blinkPackets.clear();
        blinkFlushing = false;
        eagleSneaking = false;
        eaglePlacedBlocks = 0;
        wasEagleEnabled = false;
        godBridgeSneaking = false;
        godBridgeSneakTicks = 0;
        currentblock = null;
        currentPlacementPos = null;
        currentAimPoint = null;
        pendingPlacement = null;
        pendingPlacementTicks = 0;
        pendingMovementLine = null;
        pendingFallOffPoint = null;
        pendingPlayerPosition = null;
        placementSlot = -1;
        pendingSlotRestore = -1;
        pendingSlotRestoreTicks = 0;
        placementCooldown = 0;
        placedLastTick = false;
        towerJumpOffY = Double.NaN;
        towerPulldownTriggered = false;
        godBridgeOnRightSide = false;
        headHitterCooldown = 0;        strafeMoveTicks = 0;
        lastBreezilySideways = 0.0f;
        lastBreezilyAirTime = 0L;
        ScaffoldMovementPlanner.reset();
    }

    @Override
    public void onDisable() {
        if (strafe.getValue() && strafeHypixel.getValue() && mc.player != null) {
            Vec3d velocity = mc.player.getVelocity();
            mc.player.setVelocity(velocity.x * 0.5, velocity.y, velocity.z * 0.5);
        }
        if (enabledSpeedByScaffold && ModuleManager.speed.isEnabled()) {
            ModuleManager.speed.disable();
        }
        enabledSpeedByScaffold = false;
        restoreKarhuTimer();
        if (scaffoldOwnsTimer) {
            ThunderHack.TICK_TIMER = previousTickTimer;
            scaffoldOwnsTimer = false;
        }
        flushBlinkPackets();
        restoreSilentRotation();
        // Sprint overrides are temporary module state: restore the state captured
        // on enable so ForceSprint/ForceNoSprint cannot leak after disabling Scaffold.
        if (mc.player != null) {
            if (mc.player.isSprinting() != initialClientSprinting) {
                mc.player.setSprinting(initialClientSprinting);
            }
            if (mc.player.networkHandler != null && serverSprinting != initialServerSprinting) {
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player,
                        initialServerSprinting ? ClientCommandC2SPacket.Mode.START_SPRINTING
                                : ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            }
        }
        serverSprinting = initialServerSprinting;
        if (pendingSlotRestore >= 0 && mc.player != null && mc.player.networkHandler != null) {
            InventoryUtility.switchToSilent(pendingSlotRestore);
        }
        pendingSlotRestore = -1;
        pendingSlotRestoreTicks = 0;
        if ((eagleSneaking || godBridgeSneaking) && mc.player != null && mc.player.networkHandler != null
                && !mc.options.sneakKey.isPressed()) {
            // Both features share one server-side sneak state; release it only once.
            mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                    mc.player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));
        }
        eagleSneaking = false;
        eaglePlacedBlocks = 0;
        godBridgeSneaking = false;
        godBridgeSneakTicks = 0;
        currentblock = null;
        currentPlacementPos = null;
        currentAimPoint = null;
        pendingPlacement = null;
        pendingPlacementTicks = 0;
        pendingMovementLine = null;
        pendingFallOffPoint = null;
        pendingPlayerPosition = null;
        placementCooldown = 0;
        blinkPackets.clear();
        blinkFlushing = false;
        placedLastTick = false;
        silentRotationPending = false;
        visibleRotationApplied = false;
        ScaffoldMovementPlanner.reset();
    }

    private int countAvailableBlocks() {
        int count = 0;
        if (mc.player.getOffHandStack().getItem() instanceof BlockItem
                && ScaffoldBlockItemSelection.isValid(mc.player.getOffHandStack())) {
            count += mc.player.getOffHandStack().getCount();
        }
        if (autoBlock.getValue() && !autoSwitch.is(Switch.None)) {
            int searchableSlots = autoSwitch.is(Switch.Inventory) ? 36 : 9;
            for (int slot = 0; slot < searchableSlots; slot++) {
                var stack = mc.player.getInventory().getStack(slot);
                if (ScaffoldBlockItemSelection.isValid(stack)) count += stack.getCount();
            }
        } else {
            var selected = mc.player.getInventory().getStack(mc.player.getInventory().selectedSlot);
            if (ScaffoldBlockItemSelection.isValid(selected)) count += selected.getCount();
        }
        return count;
    }

    /**
     * LiquidBounce-style movement feature group, adapted to BanClient's tick and move events.
     * Prediction and placement confirmation remain independent from movement acceleration.
     */
    private void updateMovementFeatures() {
        if (mc.player == null || mc.world == null) return;

        if (mc.player.isOnGround()) {
            groundedTellyTicks++;
            tellyAirTicks = 0;
        } else {
            groundedTellyTicks = 0;
            tellyAirTicks++;
        }

        // Reset mode drops the active rotation during its straight-ahead window.
        // Treat that as a straight state too, otherwise a non-null previous target
        // can prevent the Telly jump from ever reaching its configured tick.
        boolean tellyDoNotAimReset = telly.getValue() && technique.is(Technique.Normal)
                && tellyResetMode.is(TellyResetMode.Reset)
                && tellyAirTicks <= tellyStraightTicks.getValue()
                && groundedTellyTicks >= currentTellyJumpTicks
                && !(isTowering() && tellyAimOnTower.getValue());
        boolean tellyIsStraight = !rotate.getValue() || currentblock == null
                || tellyStraightTicks.getValue() == 0 || tellyDoNotAimReset;
        boolean tellyJumpReady = tellyResetMode.is(TellyResetMode.Reverse)
                || (tellyIsStraight && groundedTellyTicks >= currentTellyJumpTicks);
        if (telly.getValue() && technique.is(Technique.Normal) && MovementUtility.isMoving() && mc.player.isOnGround()
                && tellyJumpReady && !mc.player.isSneaking() && prePlace(false) != -1) {
            mc.player.jump();
        }

        if (acceleration.getValue()
                && (!accelerationOnlyGround.getValue() || mc.player.isOnGround())) {
            Vec3d velocity = mc.player.getVelocity();
            mc.player.setVelocity(velocity.x * speedMultiplier.getValue(), velocity.y,
                    velocity.z * speedMultiplier.getValue());
        }

        if (strafe.getValue() && MovementUtility.isMoving()
                && (!strafeOnlyGround.getValue() || mc.player.isOnGround())) {
            float yaw = MovementUtility.getMoveDirection();
            double radians = Math.toRadians(yaw);
            double speed = strafeSpeed.getValue();
            if (strafeHypixel.getValue()) {
                speed = mc.player.hasStatusEffect(StatusEffects.SPEED) ? 0.295 : 0.207;
                if (mc.player.age % 20 == 0 || strafeMoveTicks <= 7) speed = 0.09800000190734863;
            }
            Vec3d velocity = mc.player.getVelocity();
            mc.player.setVelocity(-Math.sin(radians) * speed, velocity.y,
                    Math.cos(radians) * speed);
        }
    }

    @EventHandler
    public void onPre(EventSync e) {
        preAction();
    }

    public void preAction() {
        if (visibleRotationApplied) restoreSilentRotation();
        currentblock = null;
        currentPlacementPos = null;
        currentAimPoint = null;

        if (prePlace(false) == -1) return;
        // Clutch is a fall-catch technique: do not place while grounded or rising.
        if (technique.is(Technique.Clutch) && mc.player.getVelocity().y >= -0.05) return;

        // LiquidBounce plans the placement from the predicted player position,
        // not the current feet position. Use the same position for target-cell
        // selection and face-facing tests so Scaffold can pre-aim at the edge
        // before SafeWalk reaches its stopping point.
        Vec3d predictedPlayerPosition = getPredictedPlayerPosition();
        BlockPos blockPos2 = getTargetPosition(predictedPlayerPosition);

        // Select the exact stack that the placement transaction will use. Inventory
        // mode is resolved from its source stack before the actual SWAP click.
        ItemStack placementStack = mc.player.getMainHandStack();
        if (placementSlot == -2) {
            placementStack = mc.player.getOffHandStack();
        } else if (!ScaffoldBlockItemSelection.isValid(placementStack)
                && autoBlock.getValue() && autoSwitch.is(Switch.Inventory)) {
            SearchInvResult inventoryBlock = InventoryUtility.findInInventory(stack ->
                    ScaffoldBlockItemSelection.isValid(stack)
                            && stack.getCount() >= doNotUseBelowCount.getValue());
            if (inventoryBlock.found()) placementStack = inventoryBlock.stack();
        } else if (placementSlot >= 0) {
            placementStack = mc.player.getInventory().getStack(placementSlot);
        }

        Vec3d predictedEye = predictedPlayerPosition.add(
                0.0, mc.player.getEyeHeight(mc.player.getPose()), 0.0);
        if (!ScaffoldBlockItemSelection.isValid(placementStack)) return;

        currentblock = findTechniqueTarget(blockPos2, predictedPlayerPosition, placementStack);
        if (currentblock == null || currentPlacementPos == null || currentAimPoint == null) {
            currentblock = null;
            currentPlacementPos = null;
            currentAimPoint = null;
        }

        // RequiresSight is checked against the live eye using the rotation that
        // would be sent for this target. It must not require the old camera ray
        // to already see the face before Scaffold has a chance to rotate.
        if (currentblock != null && requiresSight.getValue() && technique.is(Technique.Normal)) {
            float[] sightRotation = InteractionUtility.calculateAngle(predictedEye, currentAimPoint);
            double yaw = Math.toRadians(sightRotation[0]);
            double pitch = Math.toRadians(sightRotation[1]);
            Vec3d direction = new Vec3d(-Math.sin(yaw) * Math.cos(pitch),
                    -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
            Vec3d liveEye = InteractionUtility.getEyesPos(mc.player);
            BlockHitResult sightHit = mc.world.raycast(new RaycastContext(liveEye,
                    liveEye.add(direction.multiply(mc.player.getBlockInteractionRange())),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            if (sightHit.getType() != HitResult.Type.BLOCK
                    || !sightHit.getBlockPos().equals(currentblock.position())) {
                currentblock = null;
                currentPlacementPos = null;
                currentAimPoint = null;
            }
        }
        boolean tellyDoNotAim = telly.getValue() && technique.is(Technique.Normal)
                && tellyAirTicks <= tellyStraightTicks.getValue()
                && groundedTellyTicks >= currentTellyJumpTicks
                && !(isTowering() && tellyAimOnTower.getValue());

        if (currentblock != null && rotate.getValue()
                && !(tellyDoNotAim && tellyResetMode.is(TellyResetMode.Reset))) {
            silentOriginalYaw = mc.player.getYaw();
            silentOriginalPitch = mc.player.getPitch();
            if (tellyDoNotAim && tellyResetMode.is(TellyResetMode.Reverse)) {
                silentTargetYaw = Math.round(mc.player.getYaw() / 45.0f) * 45.0f;
                silentTargetPitch = mc.player.getPitch() < 45.0f ? 45.0f : mc.player.getPitch();
            } else if (technique.is(Technique.GodBridge) || technique.is(Technique.Breezily)) {
                if (MovementUtility.isMoving()) {
                    float movingYaw = Math.round((MovementUtility.getMoveDirection() + 180.0f) / 45.0f) * 45.0f;
                    boolean straight = Math.round(movingYaw) % 90 == 0;
                    if (technique.is(Technique.GodBridge) && straight && mc.player.isOnGround()) {
                        double radians = Math.toRadians(movingYaw);
                        double x = mc.player.getX();
                        double z = mc.player.getZ();
                        godBridgeOnRightSide = Math.floor(x + Math.cos(radians) * 0.5) != Math.floor(x)
                                || Math.floor(z + Math.sin(radians) * 0.5) != Math.floor(z);
                        BlockPos below = BlockPos.ofFloored(x, mc.player.getY() - 1.0, z);
                        BlockPos nextBelow = BlockPos.ofFloored(x + Math.cos(radians) * 0.6,
                                mc.player.getY() - 1.0, z + Math.sin(radians) * 0.6);
                        if (mc.world.getBlockState(below).isAir() && mc.world.getBlockState(nextBelow).isAir()) {
                            godBridgeOnRightSide = !godBridgeOnRightSide;
                        }
                    }
                    silentTargetYaw = technique.is(Technique.GodBridge) && straight
                            ? movingYaw + (godBridgeOnRightSide ? 45.0f : -45.0f)
                            : movingYaw;
                    silentTargetPitch = technique.is(Technique.GodBridge)
                            ? (straight ? 75.7f : 75.6f)
                            : (straight ? 80.0f : 75.6f);
                } else {
                    float[] targetRotation = InteractionUtility.calculateAngle(predictedEye, currentAimPoint);
                    silentTargetYaw = (float) (Math.floor(targetRotation[0] / 90.0f) * 90.0f + 45.0f);
                    silentTargetPitch = 75.0f;
                }
            } else if (technique.is(Technique.Expand) && currentPlacementPos != null) {
                // Expand aims at the block it wants to place, not the support
                // face. Its click verifier deliberately falls back to the planned hit.
                float[] rotations = InteractionUtility.calculateAngle(currentPlacementPos.toCenterPos());
                silentTargetYaw = rotations[0];
                silentTargetPitch = rotations[1];
            } else {
                float[] rotations = InteractionUtility.calculateAngle(predictedEye, currentAimPoint);
                silentTargetYaw = rotations[0];
                silentTargetPitch = rotations[1];
            }
            if (rotationTiming.is(RotationTiming.Normal)) {
                // Normal: let the vanilla movement packet carry the target rotation,
                // then restore only the local camera after the placement transaction.
                mc.player.setYaw(silentTargetYaw);
                mc.player.setPitch(silentTargetPitch);
                visibleRotationApplied = true;
                silentRotationPending = false;
            } else {
                // OnTick sends the look immediately before placement. OnTickSnap
                // additionally keeps the snapped rotation after the click.
                silentRotationPending = true;
            }
        }
    }

    @EventHandler
    public void onPost(EventPostSync e) {
        postAction();
    }

    public void postAction() {
        if (placementCooldown > 0) {
            restoreSilentRotation();
            return;
        }
        if (currentblock == null || currentPlacementPos == null) {
            restoreSilentRotation();
            return;
        }
        int prevItem = prePlace(true);

        if (prevItem != -1) {
            Vec3d hitPosition = currentAimPoint;
            if (hitPosition == null) {
                postPlace(prevItem);
                restoreSilentRotation();
                return;
            }

            // Use the actual hit produced by the active rotation, as upstream
            // LiquidBounce does. A fabricated BlockHitResult can place locally
            // while the server sees a different face or no block at all.
            BlockHitResult bhr = getRotationHitResult();
            if (technique.is(Technique.Expand)
                    && (bhr == null || !bhr.getBlockPos().equals(currentblock.position())
                    || bhr.getSide() != currentblock.facing())) {
                // Expand intentionally allows the planned hit behind occluding blocks,
                // matching LiquidBounce's FailedClick.PLANNED_HIT behavior.
                bhr = new BlockHitResult(currentAimPoint, currentblock.facing(), currentblock.position(), false);
            } else if (technique.is(Technique.Clutch)) {
                boolean exactHit = bhr != null && bhr.getBlockPos().equals(currentblock.position())
                        && bhr.getSide() == currentblock.facing();
                if (!exactHit) {
                    // LiquidBounce's clutch verifier traces the planned support
                    // shape directly, so an occluding block does not invalidate
                    // a catch when the active rotation still points at its face.
                    Vec3d eye = InteractionUtility.getEyesPos(mc.player);
                    float yaw = silentRotationPending ? silentTargetYaw : mc.player.getYaw();
                    float pitch = silentRotationPending ? silentTargetPitch : mc.player.getPitch();
                    double yawRadians = Math.toRadians(yaw);
                    double pitchRadians = Math.toRadians(pitch);
                    Vec3d direction = new Vec3d(-Math.sin(yawRadians) * Math.cos(pitchRadians),
                            -Math.sin(pitchRadians), Math.cos(yawRadians) * Math.cos(pitchRadians));
                    Vec3d end = eye.add(direction.multiply(mc.player.getBlockInteractionRange()));
                    BlockHitResult targetTrace = mc.world.getBlockState(currentblock.position())
                            .getOutlineShape(mc.world, currentblock.position(), ShapeContext.of(mc.player))
                            .raycast(eye, end, currentblock.position());
                    Vec3d toEye = eye.subtract(currentAimPoint);
                    double facing = new Vec3d(currentblock.facing().getUnitVector()).dotProduct(toEye);
                    if (targetTrace == null || facing <= 0.0) {
                        postPlace(prevItem);
                        restoreSilentRotation();
                        return;
                    }
                    bhr = new BlockHitResult(currentAimPoint, currentblock.facing(), currentblock.position(), false);
                }
            } else if (bhr == null || !bhr.getBlockPos().equals(currentblock.position())
                    || bhr.getSide() != currentblock.facing()) {
                postPlace(prevItem);
                restoreSilentRotation();
                return;
            }

            if (minDist.getValue() > 0.0f && bhr.getSide().getAxis() != Direction.Axis.Y) {
                Vec3d hitOffset = bhr.getPos().subtract(mc.player.getEyePos());
                double sideDistance = bhr.getSide().getAxis() == Direction.Axis.Z ? hitOffset.z : hitOffset.x;
                if (Math.abs(sideDistance) < minDist.getValue()) {
                    postPlace(prevItem);
                    restoreSilentRotation();
                    return;
                }
            }

            boolean sneak = InteractionUtility.needSneak(mc.world.getBlockState(bhr.getBlockPos()).getBlock()) && !mc.player.isSneaking();

            if (sneak)
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY));

            // Silent rotation belongs to the placement transaction. Sending it in
            // EventSync is too early: vanilla movement packets run before EventPostSync
            // and can overwrite it with the camera angles.
            if (silentRotationPending) {
                mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                        silentTargetYaw, silentTargetPitch, mc.player.isOnGround()));
            }

            if (rotationTiming.is(RotationTiming.OnTickSnap) && silentRotationPending) {
                mc.player.setYaw(silentTargetYaw);
                mc.player.setPitch(silentTargetPitch);
                silentRotationPending = false;
            }

            ScaffoldMovementPlanner.MovementLine placementLine = ScaffoldMovementPlanner.getOptimalMovementLine();
            Vec3d placementFallOff = ScaffoldMovementPlanner.getFallOffPositionOnLine(placementLine);
            Vec3d placementPlayerPosition = mc.player.getPos();

            final BlockHitResult placementHit = bhr;
            Hand hand = prevItem == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
            int originalLocalSlot = mc.player.getInventory().selectedSlot;
            boolean temporarySilentSlot = autoSwitch.is(Switch.Silent)
                    && hand == Hand.MAIN_HAND && placementSlot >= 0;
            BlockPos placedCell = placementHit.getBlockPos().offset(placementHit.getSide());
            boolean validPlacementContext = false;
            try {
                if (temporarySilentSlot) {
                    mc.player.getInventory().selectedSlot = placementSlot;
                }
                ItemStack usedStack = mc.player.getStackInHand(hand);
                if (usedStack.getItem() instanceof BlockItem blockItem) {
                    ItemPlacementContext placementContext = blockItem.getPlacementContext(
                            new ItemPlacementContext(mc.player, hand, usedStack, placementHit));
                    if (placementContext != null
                            && placementContext.canPlace()
                            && placementContext.getBlockPos().equals(currentPlacementPos)) {
                        placedCell = placementContext.getBlockPos();
                        validPlacementContext = true;
                    }
                }
                if (validPlacementContext) {
                    if (placeMode.getValue() == InteractionUtility.PlaceMode.Packet) {
                        sendSequencedPacket(id -> new PlayerInteractBlockC2SPacket(hand, placementHit, id));
                    } else {
                        mc.interactionManager.interactBlock(mc.player, hand, placementHit);
                    }
                }
            } finally {
                if (temporarySilentSlot) {
                    mc.player.getInventory().selectedSlot = originalLocalSlot;
                }
            }
            if (!validPlacementContext) {
                postPlace(prevItem);
                restoreSilentRotation();
                return;
            }

            mc.player.networkHandler.sendPacket(new HandSwingC2SPacket(hand));

            int selectedDelay = delay.getValue();
            if (randomDelay.getValue()) {
                int upperDelay = Math.max(selectedDelay, delayMax.getValue());
                selectedDelay = ThreadLocalRandom.current().nextInt(selectedDelay, upperDelay + 1);
            }
            placementCooldown = selectedDelay + 1;
            placedLastTick = true;

            if (sneak)
                mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));

            if (render.getValue())
                BlockAnimationUtility.renderBlock(placedCell, renderLineColor.getValue().getColorObject(), renderLineWidth.getValue(), renderFillColor.getValue().getColorObject(), animationMode.getValue(), renderMode.getValue());

            postPlace(prevItem);
            pendingPlacement = placedCell.toImmutable();
            pendingPlacementTicks = 0;
            pendingMovementLine = placementLine;
            pendingFallOffPoint = placementFallOff;
            pendingPlayerPosition = placementPlayerPosition;
            restoreSilentRotation();
        } else {
            restoreSilentRotation();
        }
    }

    /**
     * Ray-traces the player's active rotation against the interaction outline. Placement is only allowed when this is the planned face.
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
        Vec3d end = eye.add(direction.multiply(mc.player.getBlockInteractionRange()));
        HitResult result = mc.world.raycast(new RaycastContext(
                eye, end, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        return result instanceof BlockHitResult blockHit ? blockHit : null;
    }

    private void restoreSilentRotation() {
        if (mc.player == null) return;
        if (visibleRotationApplied) {
            mc.player.setYaw(silentOriginalYaw);
            mc.player.setPitch(silentOriginalPitch);
            visibleRotationApplied = false;
        }
        if (!silentRotationPending || mc.player.networkHandler == null) return;
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                silentOriginalYaw, silentOriginalPitch, mc.player.isOnGround()));
        silentRotationPending = false;
    }

    /**
     * Adds a placement to the movement history only after the client world has
     * observed the target changing from replaceable to a placed block. This is
     * a local world-state confirmation, not a guarantee of server acceptance.
     */
    private void confirmPendingPlacement() {
        if (pendingPlacement == null || mc.world == null) return;

        if (!mc.world.getBlockState(pendingPlacement).isReplaceable()) {
            ScaffoldMovementPlanner.trackPlacedBlock(pendingPlacement);
            ScaffoldMovementPlanner.trackPlacement(pendingMovementLine, pendingFallOffPoint, pendingPlayerPosition);
            if (eagle.getValue() && ++eaglePlacedBlocks > eagleBlocksToEagle.getValue()) {
                eaglePlacedBlocks = 0;
            }
            pendingPlacement = null;
            pendingPlacementTicks = 0;
            pendingMovementLine = null;
            pendingFallOffPoint = null;
            pendingPlayerPosition = null;
            return;
        }

        if (++pendingPlacementTicks >= 3) {
            pendingPlacement = null;
            pendingPlacementTicks = 0;
            pendingMovementLine = null;
            pendingFallOffPoint = null;
            pendingPlayerPosition = null;
        }
    }

    private boolean isTowering() {
        return !towerMode.is(TowerMode.None) && mc.options.jumpKey.isPressed()
                && countAvailableBlocks() > 0;
    }

    private boolean isDownActive() {
        return technique.is(Technique.Normal) && down.getValue() && mc.options.sneakKey.isPressed();
    }

    private boolean shouldFallOffDownBlock() {
        if (!isDownActive() || mc.player == null || mc.world == null) return false;
        BlockPos lowerSupport = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() - 2.0, mc.player.getZ());
        return mc.world.getBlockState(lowerSupport).isSideSolid(mc.world, lowerSupport,
                Direction.UP, net.minecraft.block.SideShapeType.CENTER);
    }

    private Vec3d getPredictedPlayerPosition() {
        Vec3d current = mc.player.getPos();
        if (prediction.getValue() && MovementUtility.isMoving() && !technique.is(Technique.Clutch)) {
            Vec3d predicted = ScaffoldMovementPlanner.getPredictedPlacementPosition(
                    predictionCutoffDistance.getValue(), predictionBootstrapBackoff.getValue(),
                    predictionWarmupPlacements.getValue());
            if (predicted != null) return new Vec3d(predicted.x, current.y, predicted.z);
        }
        // A null prediction means the planner has no reliable edge estimate.
        // Keep the live position instead of projecting raw velocity.
        return current;
    }

    private BlockPos getTargetPosition(Vec3d predictedPlayerPosition) {
        double x = predictedPlayerPosition.x;
        double z = predictedPlayerPosition.z;
        int playerBlockY = BlockPos.ofFloored(predictedPlayerPosition.x,
                predictedPlayerPosition.y, predictedPlayerPosition.z).getY();
        int y = playerBlockY - 1;
        if (technique.is(Technique.Clutch)) {
            // The dedicated clutch planner evaluates future layer crossings.
            // This base is only a placeholder for the shared target-finding API.
            return BlockPos.ofFloored(x, y, z);
        }
        // Match LiquidBounce's target priority: Down overrides Ceiling, and both
        // override SameY. Ceiling only activates when a non-air block is below.
        boolean towering = !towerMode.is(TowerMode.None)
                && mc.options.jumpKey.isPressed() && countAvailableBlocks() > 0;
        if (towering) {
            y = playerBlockY - 1;
        } else if (isDownActive()) {
            y = playerBlockY - 2;
        } else {
            boolean canBuildCeiling = false;
            if (technique.is(Technique.Normal) && ceiling.getValue()) {
                BlockPos belowPlayer = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() - 1.0, mc.player.getZ());
                canBuildCeiling = !mc.world.getBlockState(belowPlayer).isAir();
            }
            if (canBuildCeiling) {
                y = playerBlockY + 3;
            } else if (mc.options.jumpKey.isPressed()
                    && (!MovementUtility.isMoving() || mc.player.horizontalCollision)) {
                // LiquidBounce forces the normal below-player target while the
                // jump key is held without horizontal movement or against a wall.
                y = playerBlockY - 1;
            } else {
                if (sameYMode.is(SameYMode.On)) y = placementY;
                if (sameYMode.is(SameYMode.JumpKey)) y = mc.options.jumpKey.isPressed() ? y : placementY;
                if (sameYMode.is(SameYMode.Falling) && mc.player.getVelocity().y < 0.2) y = placementY;
            }
        }
        BlockPos target = BlockPos.ofFloored(x, y, z);
        return target;
    }

    private BlockPosWithFacing findTechniqueTarget(BlockPos base, Vec3d predictedPlayerPosition, ItemStack placementStack) {
        if (technique.is(Technique.Clutch)) {
            // The fall simulation selects viable vertical catch layers. The cell
            // itself is anchored to the live placement column, not the distant
            // horizontal point where the simulated fall later crosses that layer.
            for (ScaffoldClutchPlanner.CatchLayer layer : ScaffoldClutchPlanner.findCatchLayers(
                    mc.player, mc.world, clutchPredictionTicks.getValue(),
                    mc.player.getBlockInteractionRange())) {
                // Clutch places from the current column; only the catch height is
                // predicted. Reach and the click are evaluated from the live eye.
                BlockPosWithFacing target = findBestPlacementTarget(layer.placementCell(), mc.player.getPos(), placementStack);
                if (target != null) return target;
            }
            return null;
        }
        if (!technique.is(Technique.Expand)) {
            return findBestPlacementTarget(base, predictedPlayerPosition, placementStack);
        }
        double yaw = Math.toRadians(mc.player.getYaw());
        for (int i = 0; i <= expandLength.getValue(); i++) {
            // LiquidBounce truncates each expanded coordinate independently;
            // rounding a unit direction first over-expanded diagonal paths.
            int offsetX = (int) (-Math.sin(yaw) * i);
            int offsetZ = (int) (Math.cos(yaw) * i);
            BlockPos candidate = base.add(offsetX, 0, offsetZ);
            // The placement planner already skips occupied cells and searches
            // their neighbors, so do not discard an entire expand step here.
            BlockPosWithFacing found = findBestPlacementTarget(candidate, predictedPlayerPosition, placementStack);
            if (found != null) return found;
        }
        return null;
    }

    private Vec3d getAimPoint(BlockPosWithFacing target, Vec3d eye) {
        BlockPos pos = target.position();
        Direction face = target.facing();
        List<Vec3d> candidates = getFaceSamplePoints(pos, face);
        if (candidates.isEmpty()) {
            Vec3d fallback = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                    .add(new Vec3d(face.getUnitVector()).multiply(0.5));
            candidates.add(fallback);
        }

        if (technique.is(Technique.Normal) && rotationMode.is(RotationMode.Center)
                || technique.is(Technique.Expand) || technique.is(Technique.GodBridge)
                || technique.is(Technique.Breezily) || technique.is(Technique.Clutch)) {
            Vec3d faceCenter = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                    .add(new Vec3d(face.getUnitVector()).multiply(0.5));
            // LiquidBounce only applies an explicit planning range to Clutch.
            // Other techniques may pre-aim beyond current reach; the live-eye
            // interaction ray below decides when the click is actually possible.
            double reachSquared = technique.is(Technique.Clutch)
                    ? mc.player.getBlockInteractionRange() * mc.player.getBlockInteractionRange()
                    : Double.MAX_VALUE;
            return candidates.stream()
                    .filter(point -> point.squaredDistanceTo(eye) <= reachSquared)
                    .min((a, b) -> Double.compare(a.squaredDistanceTo(faceCenter), b.squaredDistanceTo(faceCenter)))
                    .orElse(null);
        }

        float currentYaw = mc.player.getYaw();
        float currentPitch = mc.player.getPitch();
        if (rotationMode.is(RotationMode.Random)) {
            return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        }

        if (rotationMode.is(RotationMode.EdgePoint)) {
            List<Vec3d> vertices = getFaceEdgePoints(pos, face);
            Vec3d farthest = null;
            double farthestDistance = -1.0;
            for (Vec3d vertex : vertices) {
                double distance = vertex.squaredDistanceTo(mc.player.getPos());
                if (distance > farthestDistance) {
                    farthestDistance = distance;
                    farthest = vertex;
                }
            }
            if (farthest != null) return farthest;
        }

        if (rotationMode.is(RotationMode.NearestRotation) || rotationMode.is(RotationMode.Stabilized)) {
            Vec3d nearest = getNearestRotationPoint(pos, face, eye, currentYaw, currentPitch);
            if (nearest != null) return nearest;
        }

        if (rotationMode.is(RotationMode.ReverseYaw) || rotationMode.is(RotationMode.DiagonalYaw)
                || rotationMode.is(RotationMode.AngleYaw)) {
            if (MovementUtility.isMoving()) {
                float offset = rotationMode.is(RotationMode.ReverseYaw) ? 180.0f
                        : rotationMode.is(RotationMode.DiagonalYaw) ? 75.0f : 45.0f;
                Vec3d yawPoint = getYawTargetPoint(pos, face, eye, currentYaw, offset);
                if (yawPoint != null) return yawPoint;
            }
            Vec3d fallback = getNearestRotationPoint(pos, face, eye, currentYaw, currentPitch);
            if (fallback != null) return fallback;
        }

        Vec3d best = candidates.get(0);
        double bestScore = Double.POSITIVE_INFINITY;
        boolean edge = rotationMode.is(RotationMode.EdgePoint);
        double furthest = -1.0;

        for (Vec3d candidate : candidates) {
            if (edge) {
                double distance = candidate.squaredDistanceTo(mc.player.getPos());
                if (distance > furthest) {
                    furthest = distance;
                    best = candidate;
                }
                continue;
            }

            float[] angle = InteractionUtility.calculateAngle(eye, candidate);
            double yawDelta = Math.abs(MathHelper.wrapDegrees(angle[0] - currentYaw));
            double pitchDelta = Math.abs(MathHelper.wrapDegrees(angle[1] - currentPitch));
            double score;

            if (rotationMode.is(RotationMode.ReverseYaw)
                    || rotationMode.is(RotationMode.DiagonalYaw)
                    || rotationMode.is(RotationMode.AngleYaw)) {
                double desiredOffset = rotationMode.is(RotationMode.ReverseYaw) ? 180.0
                        : rotationMode.is(RotationMode.DiagonalYaw) ? 75.0 : 45.0;
                double positive = Math.abs(MathHelper.wrapDegrees(angle[0] - (currentYaw + (float) desiredOffset)));
                double negative = Math.abs(MathHelper.wrapDegrees(angle[0] - (currentYaw - (float) desiredOffset)));
                score = Math.min(positive, negative) + pitchDelta * 0.02;
            } else {
                score = yawDelta + pitchDelta;
            }

            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    /**
     * Intersects the current view ray with the outer face plane and clamps the     * intersection to each actual collision rectangle. This avoids grid quantization
     * for the nearest-rotation modes.
     */
    private Vec3d getNearestRotationPoint(BlockPos pos, Direction face, Vec3d eye,
                                          float yaw, float pitch) {
        List<Box> boxes = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos, ShapeContext.of(mc.player)).getBoundingBoxes();
        if (boxes.isEmpty()) return null;

        boolean positive = face.getDirection() == Direction.AxisDirection.POSITIVE;
        double plane = boxes.stream().mapToDouble(box -> switch (face.getAxis()) {
            case X -> positive ? box.maxX : box.minX;
            case Y -> positive ? box.maxY : box.minY;
            case Z -> positive ? box.maxZ : box.minZ;
        }).reduce(positive ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY,
                positive ? Math::max : Math::min);

        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        Vec3d direction = new Vec3d(-Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad), Math.cos(yawRad) * cosPitch);

        double eyeAxis = switch (face.getAxis()) {
            case X -> eye.x - pos.getX();
            case Y -> eye.y - pos.getY();
            case Z -> eye.z - pos.getZ();
        };
        double directionAxis = switch (face.getAxis()) {
            case X -> direction.x;
            case Y -> direction.y;
            case Z -> direction.z;
        };
        if (Math.abs(directionAxis) < 1.0e-7) return null;
        double t = (plane - eyeAxis) / directionAxis;
        if (t <= 0.0) return null;

        Vec3d intersection = eye.add(direction.multiply(t));
        Vec3d best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Box box : boxes) {
            double boxPlane = switch (face.getAxis()) {
                case X -> positive ? box.maxX : box.minX;
                case Y -> positive ? box.maxY : box.minY;
                case Z -> positive ? box.maxZ : box.minZ;
            };
            if (Math.abs(boxPlane - plane) > 1.0e-5) continue;

            Vec3d candidate = switch (face.getAxis()) {
                case X -> new Vec3d(pos.getX() + plane,
                        pos.getY() + MathHelper.clamp(intersection.y - pos.getY(), box.minY, box.maxY),
                        pos.getZ() + MathHelper.clamp(intersection.z - pos.getZ(), box.minZ, box.maxZ));
                case Y -> new Vec3d(pos.getX() + MathHelper.clamp(intersection.x - pos.getX(), box.minX, box.maxX),
                        pos.getY() + plane,
                        pos.getZ() + MathHelper.clamp(intersection.z - pos.getZ(), box.minZ, box.maxZ));
                case Z -> new Vec3d(pos.getX() + MathHelper.clamp(intersection.x - pos.getX(), box.minX, box.maxX),
                        pos.getY() + MathHelper.clamp(intersection.y - pos.getY(), box.minY, box.maxY),
                        pos.getZ() + plane);
            };
            double distance = candidate.squaredDistanceTo(intersection);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    /**
     * Intersects the two requested yaw planes with the real outer collision face,
     * clips the segments to each face rectangle and applies the upstream 5-degree tolerance.
     */
    private Vec3d getYawTargetPoint(BlockPos pos, Direction face, Vec3d eye, float yaw, float offset) {
        List<Box> boxes = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos, ShapeContext.of(mc.player)).getBoundingBoxes();
        if (boxes.isEmpty()) return null;
        boolean positive = face.getDirection() == Direction.AxisDirection.POSITIVE;
        double plane = boxes.stream().mapToDouble(box -> switch (face.getAxis()) {
            case X -> positive ? box.maxX : box.minX;
            case Y -> positive ? box.maxY : box.minY;
            case Z -> positive ? box.maxZ : box.minZ;
        }).reduce(positive ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY,
                positive ? Math::max : Math::min);

        Vec3d best = null;
        float bestError = Float.MAX_VALUE;
        for (float sign : new float[]{1.0f, -1.0f}) {
            float targetYaw = MathHelper.wrapDegrees(yaw + sign * offset);
            double radians = Math.toRadians(targetYaw);
            double nx = Math.cos(radians);
            double nz = Math.sin(radians);
            for (Box box : boxes) {
                double boxPlane = switch (face.getAxis()) {
                    case X -> positive ? box.maxX : box.minX;
                    case Y -> positive ? box.maxY : box.minY;
                    case Z -> positive ? box.maxZ : box.minZ;
                };
                if (Math.abs(boxPlane - plane) > 1.0e-5) continue;

                double minA, maxA, minB, maxB;
                switch (face.getAxis()) {
                    case X -> { minA = box.minY; maxA = box.maxY; minB = box.minZ; maxB = box.maxZ; }
                    case Y -> { minA = box.minX; maxA = box.maxX; minB = box.minZ; maxB = box.maxZ; }
                    case Z -> { minA = box.minX; maxA = box.maxX; minB = box.minY; maxB = box.maxY; }
                    default -> throw new IllegalStateException();
                }
                double trimA = (maxA - minA) * 0.15;
                double trimB = (maxB - minB) * 0.15;
                minA += trimA; maxA -= trimA; minB += trimB; maxB -= trimB;
                Vec3d[] corners = switch (face.getAxis()) {
                    case X -> new Vec3d[]{
                            new Vec3d(pos.getX() + plane, pos.getY() + minA, pos.getZ() + minB),
                            new Vec3d(pos.getX() + plane, pos.getY() + maxA, pos.getZ() + minB),
                            new Vec3d(pos.getX() + plane, pos.getY() + maxA, pos.getZ() + maxB),
                            new Vec3d(pos.getX() + plane, pos.getY() + minA, pos.getZ() + maxB)};
                    case Y -> new Vec3d[]{
                            new Vec3d(pos.getX() + minA, pos.getY() + plane, pos.getZ() + minB),
                            new Vec3d(pos.getX() + maxA, pos.getY() + plane, pos.getZ() + minB),
                            new Vec3d(pos.getX() + maxA, pos.getY() + plane, pos.getZ() + maxB),
                            new Vec3d(pos.getX() + minA, pos.getY() + plane, pos.getZ() + maxB)};
                    case Z -> new Vec3d[]{
                            new Vec3d(pos.getX() + minA, pos.getY() + minB, pos.getZ() + plane),
                            new Vec3d(pos.getX() + maxA, pos.getY() + minB, pos.getZ() + plane),
                            new Vec3d(pos.getX() + maxA, pos.getY() + maxB, pos.getZ() + plane),
                            new Vec3d(pos.getX() + minA, pos.getY() + maxB, pos.getZ() + plane)};
                };

                List<Vec3d> intersections = new ArrayList<>();
                for (int i = 0; i < corners.length; i++) {
                    Vec3d a = corners[i];
                    Vec3d b = corners[(i + 1) % corners.length];
                    double da = nx * (a.x - eye.x) + nz * (a.z - eye.z);
                    double db = nx * (b.x - eye.x) + nz * (b.z - eye.z);
                    if (Math.abs(da) < 1.0e-8 && !intersections.contains(a)) intersections.add(a);
                    if ((da < 0 && db > 0) || (da > 0 && db < 0)) {
                        Vec3d point = a.add(b.subtract(a).multiply(da / (da - db)));
                        if (!intersections.contains(point)) intersections.add(point);
                    }
                }
                if (intersections.size() < 2) continue;
                Vec3d start = intersections.get(0);
                Vec3d end = intersections.get(1);
                for (Vec3d point : intersections) {
                    if (point.squaredDistanceTo(start) > end.squaredDistanceTo(start)) end = point;
                }
                float startYaw = yawToPoint(eye, start);
                float endYaw = yawToPoint(eye, end);
                float yawDiff = MathHelper.wrapDegrees(endYaw - startYaw);
                float targetDiff = MathHelper.wrapDegrees(targetYaw - startYaw);
                float t = yawDiff == 0.0f ? 0.0f : MathHelper.clamp(targetDiff / yawDiff, 0.0f, 1.0f);
                Vec3d candidate = start.add(end.subtract(start).multiply(t));
                float error = Math.abs(MathHelper.wrapDegrees(yawToPoint(eye, candidate) - targetYaw));
                if (error <= 5.0f && error < bestError) {
                    bestError = error;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private float yawToPoint(Vec3d eye, Vec3d point) {
        Vec3d delta = point.subtract(eye);
        return MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
    }

    private List<Vec3d> getFaceEdgePoints(BlockPos pos, Direction face) {
        List<Vec3d> points = new ArrayList<>();
        List<Box> boxes = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos, ShapeContext.of(mc.player)).getBoundingBoxes();
        if (boxes.isEmpty()) return points;
        boolean positive = face.getDirection() == Direction.AxisDirection.POSITIVE;
        double plane = boxes.stream().mapToDouble(box -> switch (face.getAxis()) {
            case X -> positive ? box.maxX : box.minX;
            case Y -> positive ? box.maxY : box.minY;
            case Z -> positive ? box.maxZ : box.minZ;
        }).reduce(positive ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY,
                positive ? Math::max : Math::min);
        for (Box box : boxes) {
            double boxPlane = switch (face.getAxis()) {
                case X -> positive ? box.maxX : box.minX;
                case Y -> positive ? box.maxY : box.minY;
                case Z -> positive ? box.maxZ : box.minZ;
            };
            if (Math.abs(boxPlane - plane) > 1.0e-5) continue;
            double minA = face.getAxis() == Direction.Axis.X ? box.minY : box.minX;
            double maxA = face.getAxis() == Direction.Axis.X ? box.maxY : box.maxX;
            double minB = face.getAxis() == Direction.Axis.Z ? box.minY : box.minZ;
            double maxB = face.getAxis() == Direction.Axis.Z ? box.maxY : box.maxZ;
            if (face.getAxis() == Direction.Axis.Y) {
                minA = box.minX; maxA = box.maxX; minB = box.minZ; maxB = box.maxZ;
            } else if (face.getAxis() == Direction.Axis.Z) {
                minA = box.minX; maxA = box.maxX; minB = box.minY; maxB = box.maxY;
            }
            for (double a : new double[]{minA, maxA}) for (double b : new double[]{minB, maxB}) {
                Vec3d point = switch (face.getAxis()) {
                    case X -> new Vec3d(pos.getX() + plane, pos.getY() + a, pos.getZ() + b);
                    case Y -> new Vec3d(pos.getX() + a, pos.getY() + plane, pos.getZ() + b);
                    case Z -> new Vec3d(pos.getX() + a, pos.getY() + b, pos.getZ() + plane);
                };
                if (!points.contains(point)) points.add(point);
            }
        }
        return points;
    }

    /**
     * Samples the real interaction-outline rectangles on the requested side instead of assuming
     * every block has a full 1x1 face (slabs, stairs and other partial blocks included).
     */
    private List<Vec3d> getFaceSamplePoints(BlockPos pos, Direction face) {
        return getFaceSamplePoints(pos, face, 9);
    }

    private List<Vec3d> getFaceSamplePoints(BlockPos pos, Direction face, int divisions) {
        List<Vec3d> points = new ArrayList<>();
        List<Box> boxes = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos, ShapeContext.of(mc.player)).getBoundingBoxes();
        if (boxes.isEmpty()) return points;

        // Select the outermost plane in the requested direction. This also handles
        // slabs and stairs whose clickable surface is not on the block's 0/1 boundary.
        boolean positive = face.getDirection() == Direction.AxisDirection.POSITIVE;
        double plane = boxes.stream().mapToDouble(box -> switch (face.getAxis()) {
            case X -> positive ? box.maxX : box.minX;
            case Y -> positive ? box.maxY : box.minY;
            case Z -> positive ? box.maxZ : box.minZ;
        }).reduce(positive ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY,
                positive ? Math::max : Math::min);

        for (Box box : boxes) {
            double boxPlane = switch (face.getAxis()) {
                case X -> positive ? box.maxX : box.minX;
                case Y -> positive ? box.maxY : box.minY;
                case Z -> positive ? box.maxZ : box.minZ;
            };
            if (Math.abs(boxPlane - plane) > 1.0e-5) continue;

            switch (face.getAxis()) {
                case X -> {
                    for (int u = 1; u <= divisions; u++) for (int v = 1; v <= divisions; v++)
                        points.add(new Vec3d(pos.getX() + plane,
                                pos.getY() + box.minY + (box.maxY - box.minY) * u / (divisions + 1.0),
                                pos.getZ() + box.minZ + (box.maxZ - box.minZ) * v / (divisions + 1.0)));
                }
                case Y -> {
                    for (int u = 1; u <= divisions; u++) for (int v = 1; v <= divisions; v++)
                        points.add(new Vec3d(pos.getX() + box.minX + (box.maxX - box.minX) * u / (divisions + 1.0),
                                pos.getY() + plane,
                                pos.getZ() + box.minZ + (box.maxZ - box.minZ) * v / (divisions + 1.0)));
                }
                case Z -> {
                    for (int u = 1; u <= divisions; u++) for (int v = 1; v <= divisions; v++)
                        points.add(new Vec3d(pos.getX() + box.minX + (box.maxX - box.minX) * u / (divisions + 1.0),
                                pos.getY() + box.minY + (box.maxY - box.minY) * v / (divisions + 1.0),
                                pos.getZ() + plane));
                }
            }
        }
        return points;
    }

    /**
     * LiquidBounce tower motion is tick-driven, not placement-driven. Remember the
     * take-off height and only re-trigger the jump after reaching the configured apex.
     */
    /**
     * LiquidBounce HeadHitter: jump while moving when a low ceiling prevents a normal jump.
     */
    /**
     * Sprint state can be controlled independently on the client and on the server,
     * matching LiquidBounce's SprintControl modes without depending on its event bus.
     */
    /**
     * Applies LiquidBounce's StrafeOnJump behavior on the first airborne tick.
     */
    private void updateJumpStrafe() {
        if (mc.player == null || !strafeOnJump.getValue()) return;
        boolean onGround = mc.player.isOnGround();
        if (wasOnGround && !onGround && MovementUtility.isMoving()) {
            float yaw = Math.round((MovementUtility.getMoveDirection() + 180.0f) / 45.0f) * 45.0f;
            boolean straight = Math.round(yaw) % 90 == 0;
            double minSpeed = straight ? straightJumpSpeed.getValue() : diagonalJumpSpeed.getValue();
            double maxSpeed = straight ? straightJumpSpeedMax.getValue() : diagonalJumpSpeedMax.getValue();
            double lower = Math.min(minSpeed, maxSpeed);
            double upper = Math.max(minSpeed, maxSpeed);
            double speed = ThreadLocalRandom.current().nextDouble(lower, upper + 1.0E-6);
            double radians = Math.toRadians(yaw);
            Vec3d velocity = mc.player.getVelocity();
            mc.player.setVelocity(-Math.sin(radians) * speed, velocity.y,
                    Math.cos(radians) * speed);
        }
    }

    private void updateSprintControl() {
        if (mc.player == null || mc.player.networkHandler == null) return;
        boolean moving = MovementUtility.isMoving();
        boolean client = mc.player.isSprinting();
        boolean desiredClient = applySprintMode(clientSprint.getValue(), client, moving);
        if (desiredClient != client) mc.player.setSprinting(desiredClient);

        boolean desiredServer = applySprintMode(serverSprint.getValue(), serverSprinting, moving);
        if (desiredServer != serverSprinting) {
            mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player,
                    desiredServer ? ClientCommandC2SPacket.Mode.START_SPRINTING
                            : ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            serverSprinting = desiredServer;
        }
    }

    private boolean applySprintMode(SprintMode mode, boolean current, boolean moving) {
        return switch (mode) {
            case DoNotChange -> current;
            case ForceSprint -> moving;
            case ForceNoSprint -> false;
            case NoSprintOnPlace -> placedLastTick ? false : current;
            case NoSprintOnGround -> !mc.player.isOnGround();
        };
    }

    private int randomIntBetween(int first, int second) {
        int min = Math.min(first, second);
        int max = Math.max(first, second);
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private void updateHeadHitter() {
        if (mc.player == null || mc.world == null || !headHitter.getValue()
                || !technique.is(Technique.Normal)) {
            headHitterCooldown = 0;
            return;
        }
        if (headHitterCooldown > 0) {
            headHitterCooldown--;
            return;
        }
        BlockPos above = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() + 2.0, mc.player.getZ());
        if (mc.player.isOnGround() && MovementUtility.isMoving()
                && !mc.world.getBlockState(above).getCollisionShape(mc.world, above).isEmpty()) {
            mc.player.jump();
            headHitterCooldown = randomIntBetween(headHitterJumpDelay.getValue(), headHitterJumpDelayMax.getValue());
        }
    }

    private void applyKarhuTimer() {
        if (!karhuTimerApplied) {
            previousKarhuTimer = ThunderHack.TICK_TIMER;
            karhuTimerApplied = true;
        }
        ThunderHack.TICK_TIMER = towerKarhuTimer.getValue();
    }

    private void restoreKarhuTimer() {
        if (!karhuTimerApplied) return;
        ThunderHack.TICK_TIMER = previousKarhuTimer;
        karhuTimerApplied = false;
    }

    private void updateTowerMotion() {
        if (mc.player == null || mc.world == null) return;

        if (!mc.options.jumpKey.isPressed() || countAvailableBlocks() <= 0) {
            restoreKarhuTimer();
            towerJumpOffY = Double.NaN;
            towerPulldownTriggered = false;
            return;
        }

        // Motion, Pulldown, Karhu and Vulcan depend on LiquidBounce's widened
        // isBlockBelow probe. Hypixel does not: it continues its bounce/drop cycle
        // while airborne, so applying this guard to every mode cuts the jump short.
        if (!towerMode.is(TowerMode.Hypixel)) {
            Box supportProbe = mc.player.getBoundingBox().expand(0.5, 0.0, 0.5).offset(0.0, -1.05, 0.0);
            if (!mc.world.getBlockCollisions(mc.player, supportProbe).iterator().hasNext()) {
                restoreKarhuTimer();
                towerJumpOffY = Double.NaN;
                towerPulldownTriggered = false;
                return;
            }
        }

        if (!towerMode.is(TowerMode.Karhu)) {
            restoreKarhuTimer();
        }

        if (towerMode.is(TowerMode.Motion)) {
            if (mc.player.isOnGround()) {
                towerJumpOffY = mc.player.getY();
                return;
            }
            if (Double.isNaN(towerJumpOffY)) return;

            if (mc.player.getY() > towerJumpOffY + towerTriggerHeight.getValue()) {
                // LiquidBounce truncates toward zero rather than flooring; this matters below Y=0.
                double snappedY = (int) mc.player.getY();
                Vec3d velocity = mc.player.getVelocity();
                mc.player.setPosition(mc.player.getX(), snappedY, mc.player.getZ());
                mc.player.setVelocity(velocity.x * towerSlow.getValue(), towerMotion.getValue(),
                        velocity.z * towerSlow.getValue());
                towerJumpOffY = snappedY;
            }
        } else if (towerMode.is(TowerMode.Pulldown)) {
            // Trigger once per jump after upward motion slows, as the upstream sequence handler does.
            if (mc.player.isOnGround()) {
                towerPulldownTriggered = false;
            } else if (!towerPulldownTriggered
                    && mc.player.getVelocity().y < towerPulldownTrigger.getValue()) {
                mc.player.setVelocity(mc.player.getVelocity().x, -1.0, mc.player.getVelocity().z);
                towerPulldownTriggered = true;
            }
        } else if (towerMode.is(TowerMode.Karhu)) {
            if (mc.player.isOnGround()) {
                towerPulldownTriggered = false;
                restoreKarhuTimer();
                return;
            }

            applyKarhuTimer();

            if (towerKarhuPulldown.getValue() && !towerPulldownTriggered
                    && mc.player.getVelocity().y < towerKarhuTrigger.getValue()) {
                mc.player.setVelocity(mc.player.getVelocity().x,
                        mc.player.getVelocity().y - 1.0, mc.player.getVelocity().z);
                towerPulldownTriggered = true;
            }
        } else if (towerMode.is(TowerMode.Hypixel)) {
            // LiquidBounce Hypixel profile: a short jump followed by a controlled
            // downward pulse. It is intended for stationary tower placement.
            if (MovementUtility.isMoving()) return;
            if (mc.player.isOnGround()) {
                mc.player.setVelocity(mc.player.getVelocity().x, towerHypixelBounce.getValue(),
                        mc.player.getVelocity().z);
            } else if (mc.player.getVelocity().y <= 0.0 && mc.player.getVelocity().y >= -0.09) {
                mc.player.setVelocity(mc.player.getVelocity().x, towerHypixelDrop.getValue(),
                        mc.player.getVelocity().z);
            }
        } else if (towerMode.is(TowerMode.Vulcan)) {
            // Port of LiquidBounce's alternating Vulcan tower motion profile.
            if (mc.player.age % 2 == 0) {
                mc.player.setVelocity(mc.player.getVelocity().x, 0.7, mc.player.getVelocity().z);
            } else {
                double yMotion = MovementUtility.isMoving() ? 0.42 : 0.6;
                mc.player.setVelocity(mc.player.getVelocity().x, yMotion, mc.player.getVelocity().z);
            }
        } else {
            towerJumpOffY = Double.NaN;
        }
    }

    /**
     * Searches the complete local placement neighborhood and ranks viable supports
     * by distance to the intended placement cell. The old implementation returned
     * the first match in a hard-coded direction order, biasing targets to +X/-X.
     */
    /**
     * LiquidBounce-style target planning adapted to Yarn: inspect the normal scaffold
     * offset set, then evaluate every usable face of every neighboring support shape.
     * Unlike InteractionUtility.checkNearBlocks this does not assume a full solid cube
     * and does not let a fixed WEST/EAST/NORTH/SOUTH order decide the target.
     */
    private BlockPosWithFacing findBestPlacementTarget(BlockPos intendedTarget, Vec3d predictedPlayerPosition,
                                                               ItemStack placementStack) {
        if (mc.player == null || mc.world == null || placementStack == null
                || !(placementStack.getItem() instanceof BlockItem blockItem)) return null;

        // Match LiquidBounce's early-out: a solid support at the requested cell
        // means this step is already covered. Do not search sideways and place
        // an unrelated block merely because a neighbor happens to be empty.
        if (mc.world.getBlockState(intendedTarget).isSideSolid(mc.world, intendedTarget,
                Direction.UP, net.minecraft.block.SideShapeType.CENTER)) return null;

        int[] horizontalOffsets = technique.is(Technique.Clutch)
                ? new int[]{0, -1, 1, -2, 2, -3, 3, -4, 4}
                : isDownActive() ? new int[]{0, -1, 1, -2, 2}
                : new int[]{0, -1, 1};
        List<BlockPos> targets = new ArrayList<>();
        for (int y : new int[]{0, -1}) {
            for (int x : horizontalOffsets) {
                for (int z : horizontalOffsets) {
                    targets.add(intendedTarget.add(x, y, z));
                }
            }
        }

        ScaffoldMovementPlanner.MovementLine optimalLine = technique.is(Technique.Normal)
                ? ScaffoldMovementPlanner.getOptimalMovementLine() : null;
        Vec3d priorityPosition = technique.is(Technique.Clutch)
                ? new Vec3d(predictedPlayerPosition.x, intendedTarget.getY() + 0.5, predictedPlayerPosition.z)
                : predictedPlayerPosition;
        targets.sort((first, second) -> {
            Vec3d firstCenter = first.toCenterPos();
            Vec3d secondCenter = second.toCenterPos();
            double firstDistance = optimalLine == null
                    ? firstCenter.squaredDistanceTo(priorityPosition)
                    : optimalLine.getNearestPoint(firstCenter).squaredDistanceTo(firstCenter);
            double secondDistance = optimalLine == null
                    ? secondCenter.squaredDistanceTo(priorityPosition)
                    : optimalLine.getNearestPoint(secondCenter).squaredDistanceTo(secondCenter);
            int comparison = Double.compare(firstDistance, secondDistance);
            if (comparison != 0) return comparison;
            comparison = Integer.compare(first.getY(), second.getY());
            if (comparison != 0) return comparison;
            comparison = Integer.compare(first.getX(), second.getX());
            return comparison != 0 ? comparison : Integer.compare(first.getZ(), second.getZ());
        });

        Vec3d predictedEye = predictedPlayerPosition.add(
                0.0, mc.player.getEyeHeight(mc.player.getPose()), 0.0);
        double reach = mc.player.getBlockInteractionRange();

        for (BlockPos target : targets) {
            if (!mc.world.getBlockState(target).isReplaceable()) continue;

            if (technique.is(Technique.Clutch)) {
                BlockPos below = target.down();
                if (mc.world.getBlockState(below).isSideSolid(mc.world, below,
                        Direction.UP, net.minecraft.block.SideShapeType.CENTER)) continue;
            }

            boolean occupied = mc.world.getNonSpectatingEntities(Entity.class, new Box(target)).stream()
                    .anyMatch(entity -> entity != mc.player
                            && !(entity instanceof ItemEntity)
                            && !(entity instanceof ExperienceOrbEntity));
            if (occupied) continue;

            BlockPosWithFacing bestTarget = null;
            Vec3d bestPoint = null;
            double bestFacing = Double.NEGATIVE_INFINITY;

            for (Direction face : Direction.values()) {
                BlockPos neighbor = target.offset(face.getOpposite());
                // Vanilla can place either by clicking the neighboring support
                // or by replacing a shaped/replaceable block at the target cell.
                for (BlockPos clickedPos : new BlockPos[]{neighbor, target}) {
                    if (mc.world.getBlockState(clickedPos)
                            .getOutlineShape(mc.world, clickedPos, ShapeContext.of(mc.player)).isEmpty()) continue;

                    BlockPosWithFacing candidate = new BlockPosWithFacing(clickedPos, face);
                    Vec3d point = getAimPoint(candidate, predictedEye);
                    if (point == null) continue;

                    Vec3d toEye = predictedEye.subtract(point);
                    double distance = toEye.length();
                    if (distance < 1.0E-6 || (technique.is(Technique.Clutch) && distance > reach)) continue;

                    double facing = new Vec3d(face.getUnitVector())
                            .dotProduct(toEye.multiply(1.0 / distance));
                    if (facing <= 0.0 && !technique.is(Technique.Expand) && !isDownActive()) continue;

                    BlockHitResult plannedHit = new BlockHitResult(point, face, clickedPos, false);
                    ItemPlacementContext placementContext = blockItem.getPlacementContext(
                            new ItemPlacementContext(mc.player, placementSlot == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND,
                                    placementStack, plannedHit));
                    if (placementContext == null
                            || !placementContext.getBlockPos().equals(target)
                            || !placementContext.canPlace()) continue;

                    if (facing > bestFacing) {
                        bestFacing = facing;
                        bestTarget = candidate;
                        bestPoint = point;
                    }
                }
            }

            // LiquidBounce returns the first viable offset in priority order;
            // faces within that cell are ranked by how directly they face the
            // predicted eye. Keep the exact point used for placement verification.
            if (bestTarget != null) {
                currentPlacementPos = target.toImmutable();
                currentAimPoint = bestPoint;
                return bestTarget;
            }
        }

        return null;
    }

    private int prePlace(boolean swap) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null)
            return -1;

        placementSlot = -1;

        boolean offhandValid = ScaffoldBlockItemSelection.isValid(mc.player.getOffHandStack())
                && mc.player.getOffHandStack().getCount() >= doNotUseBelowCount.getValue();
        boolean mainHandValid = ScaffoldBlockItemSelection.isValid(mc.player.getMainHandStack())
                && mc.player.getMainHandStack().getCount() >= doNotUseBelowCount.getValue();

        if (offhandValid && !mainHandValid) {
            placementSlot = -2;
            return -2;
        }

        if (mainHandValid) {
            placementSlot = mc.player.getInventory().selectedSlot;
            if (!alwaysHoldBlock.getValue() || !autoBlock.getValue()) return placementSlot;
        }

        // AlwaysHoldBlock is subordinate to AutoBlock. A stale enabled value
        // must not silently turn auto-switching back on after AutoBlock is disabled.
        if (!autoBlock.getValue())
            return -1;

        int prevSlot = mc.player.getInventory().selectedSlot;

        SearchInvResult hotbarResult = InventoryUtility.findInHotBar(i ->
                ScaffoldBlockItemSelection.isValid(i)
                        && !ScaffoldBlockItemSelection.isUnfavourable(i)
                        && i.getCount() >= doNotUseBelowCount.getValue());
        if (!hotbarResult.found()) {
            hotbarResult = InventoryUtility.findInHotBar(i ->
                    ScaffoldBlockItemSelection.isValid(i)
                            && i.getCount() >= doNotUseBelowCount.getValue());
        }

        SearchInvResult invResult = InventoryUtility.findInInventory(i ->
                ScaffoldBlockItemSelection.isValid(i)
                        && !ScaffoldBlockItemSelection.isUnfavourable(i)
                        && i.getCount() >= doNotUseBelowCount.getValue());
        if (!invResult.found()) {
            invResult = InventoryUtility.findInInventory(i ->
                    ScaffoldBlockItemSelection.isValid(i)
                            && i.getCount() >= doNotUseBelowCount.getValue());
        }

        boolean hasUsableSource = switch (autoSwitch.getValue()) {
            case Inventory -> invResult.found();
            case Normal, Silent -> hotbarResult.found();
            case None -> mainHandValid;
        };
        if (!hasUsableSource) return -1;

        // Inventory-mode SWAP uses PlayerScreenHandler slot ids. A container or
        // BedWars shop screen has a different slot layout, so never issue these
        // clicks against an unrelated handler.
        if (autoSwitch.is(Switch.Inventory)
                && mc.player.currentScreenHandler != mc.player.playerScreenHandler) {
            return -1;
        }

        if (autoSwitch.is(Switch.None)) {
            placementSlot = mc.player.getInventory().selectedSlot;
            return mainHandValid ? placementSlot : -1;
        }

        if (hotbarResult.found()) placementSlot = hotbarResult.slot();
        if (swap) {
            switch (autoSwitch.getValue()) {
                case Inventory -> {
                    prevSlot = invResult.slot();
                    int selectedHotbarHandlerSlot = 36 + mc.player.getInventory().selectedSlot;
                    mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, prevSlot,
                            selectedHotbarHandlerSlot, SlotActionType.SWAP, mc.player);
                    sendPacket(new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
                    placementSlot = mc.player.getInventory().selectedSlot;
                }
                case Normal -> hotbarResult.switchTo();
                case Silent -> hotbarResult.switchToSilent();
                case None -> { return -1; }
            }
        }

        return prevSlot;
    }

    private void postPlace(int prevSlot) {
        if (prevSlot == -1 || prevSlot == -2)
            return;

        switch (autoSwitch.getValue()) {
            case Inventory -> {
                int selectedHotbarHandlerSlot = 36 + mc.player.getInventory().selectedSlot;
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, prevSlot,
                        selectedHotbarHandlerSlot, SlotActionType.SWAP, mc.player);
                sendPacket(new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
            }
            case Normal -> InventoryUtility.switchTo(prevSlot);
            case Silent -> {
                if (slotResetDelay.getValue() <= 0) {
                    InventoryUtility.switchToSilent(prevSlot);
                } else {
                    pendingSlotRestore = prevSlot;
                    pendingSlotRestoreTicks = slotResetDelay.getValue();
                }
            }
            case None -> { }
        }
    }

    /**
     * GodBridge recovery is only useful when the player is grounded and the
     * movement step leaves the inner foot area unsupported while some part of
     * the player is still grounded. Probe near the feet for the predicted step,
     * and a slightly wider foot-level probe for current support so an already
     * overhanging inner foot area is not mistaken for a safe position.
     */
    private boolean isApproachingUnsupportedEdge(double x, double z) {
        double movementLength = Math.sqrt(x * x + z * z);
        if (movementLength < 1.0E-4) return false;
        double probeScale = Math.max(1.0, ledgeEdgeDistance.getValue() / movementLength);
        return mc.player.isOnGround() && !mc.player.noClip
                && hasAnyFootSupportAtOffset(0.0D, 0.0D)
                && !hasFootSupportAtOffset(x * probeScale, z * probeScale);
    }

    private boolean hasAnyFootSupportAtOffset(double x, double z) {
        return hasFootSupportAtOffset(x, z, 0.01D);
    }

    private boolean hasFootSupportAtOffset(double x, double z) {
        return hasFootSupportAtOffset(x, z, 0.1D);
    }

    private boolean hasFootSupportAtOffset(double x, double z, double inset) {
        Box playerBox = mc.player.getBoundingBox();
        Box footArea = new Box(
                playerBox.minX + inset, playerBox.minY - 0.08, playerBox.minZ + inset,
                playerBox.maxX - inset, playerBox.minY + 1.0E-3, playerBox.maxZ - inset
        ).offset(x, 0.0, z);
        double feetY = playerBox.minY;
        BlockPos min = BlockPos.ofFloored(footArea.minX, feetY - 2.0, footArea.minZ);
        BlockPos max = BlockPos.ofFloored(footArea.maxX, feetY + 1.0E-3, footArea.maxZ);

        for (BlockPos pos : BlockPos.iterate(min, max)) {
            for (Box shape : mc.world.getBlockState(pos).getOutlineShape(mc.world, pos, ShapeContext.of(mc.player)).getBoundingBoxes()) {
                double topY = pos.getY() + shape.maxY;
                if (topY > feetY + 1.0E-3 || topY < feetY - 0.08) continue;

                double minX = pos.getX() + shape.minX;
                double maxX = pos.getX() + shape.maxX;
                double minZ = pos.getZ() + shape.minZ;
                double maxZ = pos.getZ() + shape.maxZ;
                if (minX < footArea.maxX && maxX > footArea.minX
                        && minZ < footArea.maxZ && maxZ > footArea.minZ) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isOffsetBBEmpty(double x, double z) {
        return !mc.world.getBlockCollisions(mc.player, mc.player.getBoundingBox().expand(-0.1, 0, -0.1).offset(x, -1, z)).iterator().hasNext();
    }
}