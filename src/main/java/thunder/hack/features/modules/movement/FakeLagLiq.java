// SPDX-License-Identifier: GPL-3.0-only

package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.AdvancementTabC2SPacket;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.HealthUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import thunder.hack.events.impl.EventTick;
import thunder.hack.events.impl.PacketEvent;
import thunder.hack.features.modules.Module;
import thunder.hack.setting.Setting;
import thunder.hack.utility.render.Render3DEngine;

import java.awt.Color;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

/**
 * FakeLag behavior adapted for ThunderHack's packet event system.
 * Queues outgoing packets and flushes them on configured interactions,
 * server corrections, unsafe movement states, or the configured timeout.
 */
public class FakeLagLiq extends Module {
    public FakeLagLiq() {
        super("FakeLagLiq", Category.COMBAT);
    }

    private final Setting<Mode> mode = new Setting<>("Mode", Mode.Dynamic);
    private final Setting<Float> rangeMin = new Setting<>("RangeMin", 2.0f, 0.0f, 10.0f, v -> mode.is(Mode.Dynamic));
    private final Setting<Float> rangeMax = new Setting<>("RangeMax", 5.0f, 0.0f, 10.0f, v -> mode.is(Mode.Dynamic));
    private final Setting<Integer> minDelay = new Setting<>("MinDelay", 300, 0, 1000);
    private final Setting<Integer> maxDelay = new Setting<>("MaxDelay", 600, 0, 1000);
    private final Setting<Integer> recoilTime = new Setting<>("RecoilTime", 250, 0, 1000);
    private final Setting<Boolean> flushOnEntityInteract = new Setting<>("FlushOnEntityInteract", true);
    private final Setting<Boolean> flushOnBlockInteract = new Setting<>("FlushOnBlockInteract", true);
    private final Setting<Boolean> flushOnAction = new Setting<>("FlushOnAction", true);
    private final Setting<Integer> maxPackets = new Setting<>("MaxPackets", 500, 20, 2000);
    private final Setting<Boolean> renderServerBox = new Setting<>("RenderServerBox", true);

    private final Queue<Packet<?>> delayedPackets = new ConcurrentLinkedQueue<>();
    private long burstStartedAt;
    private long activeDelay;
    private long recoilUntil;
    private Vec3d lastServerPosition;
    private boolean flushing;

    @Override
    public synchronized void onEnable() {
        delayedPackets.clear();
        burstStartedAt = 0L;
        activeDelay = 0L;
        recoilUntil = 0L;
        lastServerPosition = mc.player == null ? null : mc.player.getPos();
        flushing = false;
    }

    @Override
    public void onDisable() {
        flush();
    }

    @Override
    public synchronized void onLogout() {
        delayedPackets.clear();
        burstStartedAt = 0L;
        activeDelay = 0L;
        recoilUntil = 0L;
        lastServerPosition = null;
        flushing = false;
    }

    @Override
    public String getDisplayInfo() {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            return "§7Waiting";
        }
        if (shouldPauseLag()) {
            return "§cPaused";
        }
        if (mode.is(Mode.Dynamic) && !shouldLag()) {
            return "§cIdle";
        }
        int queued = delayedPackets.size();
        if (queued == 0) {
            return "§eReady";
        }
        return "§aLagging §f" + queued + "§7/" + maxPackets.getValue();
    }

    @Override
    public void onRender3D(MatrixStack matrices) {
        if (!renderServerBox.getValue() || fullNullCheck() || lastServerPosition == null) return;

        Vec3d serverOffset = lastServerPosition.subtract(mc.player.getPos());
        Box serverPlayerBox = mc.player.getBoundingBox().offset(serverOffset);

        // Blue translucent box marks the position represented by the last movement packet sent to the server.
        Render3DEngine.drawFilledBox(matrices, serverPlayerBox, new Color(75, 145, 255, 28));
        Render3DEngine.drawBoxOutline(serverPlayerBox, new Color(90, 165, 255, 220), 1.5f);
    }

    @EventHandler
    public synchronized void onPacketSend(PacketEvent.Send event) {
        if (event.isCancelled() || fullNullCheck()) return;
        if (lastServerPosition == null) lastServerPosition = mc.player.getPos();

        Packet<?> packet = event.getPacket();
        if (shouldPauseLag()) {
            flush();
            if (packet instanceof PlayerMoveC2SPacket) {
                lastServerPosition = mc.player.getPos();
            }
            return;
        }

        if (shouldPassWithoutLag(packet)) return;

        if (shouldFlushFor(packet)) {
            flush();
            return;
        }

        if (System.currentTimeMillis() < recoilUntil || !shouldLag()) {
            flush();
            if (packet instanceof PlayerMoveC2SPacket) {
                lastServerPosition = mc.player.getPos();
            }
            return;
        }

        if (delayedPackets.isEmpty()) {
            burstStartedAt = System.currentTimeMillis();
            activeDelay = chooseDelay();
        }

        event.cancel();
        delayedPackets.add(packet);

        if (delayedPackets.size() >= maxPackets.getValue()) {
            flush();
        }
    }

    private boolean shouldPauseLag() {
        return mc.currentScreen != null || mc.player.isUsingItem()
                || mc.player.isTouchingWater() || mc.player.isInLava();
    }

    private boolean shouldPassWithoutLag(Packet<?> packet) {
        return packet instanceof ChatMessageC2SPacket
                || packet instanceof TeleportConfirmC2SPacket
                || packet instanceof KeepAliveC2SPacket
                || packet instanceof AdvancementTabC2SPacket
                || packet instanceof ClientStatusC2SPacket;
    }

    @EventHandler
    public synchronized void onPacketReceive(PacketEvent.Receive event) {
        Packet<?> packet = event.getPacket();
        boolean playerVelocity = packet instanceof EntityVelocityUpdateS2CPacket velocity
                && mc.player != null && velocity.getId() == mc.player.getId();
        boolean playerDamaged = packet instanceof HealthUpdateS2CPacket health
                && mc.player != null && health.getHealth() < mc.player.getHealth();
        boolean worldTransition = packet instanceof GameJoinS2CPacket
                || packet instanceof PlayerRespawnS2CPacket
                || packet instanceof PlayerPositionLookS2CPacket;
        if (playerVelocity || playerDamaged || packet instanceof ExplosionS2CPacket || worldTransition) {
            flush();
            if (worldTransition) {
                lastServerPosition = null;
            }
        }
    }

    @EventHandler
    public synchronized void onTick(EventTick event) {
        if (delayedPackets.isEmpty()) return;

        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null
                || shouldPauseLag() || !shouldLag()) {
            flush();
            return;
        }

        if (System.currentTimeMillis() - burstStartedAt >= activeDelay) {
            flush();
        }
    }

    private boolean shouldLag() {
        if (mode.getValue() == Mode.Constant) return true;
        if (mc.player == null || mc.world == null) return false;

        double min = Math.min(rangeMin.getValue(), rangeMax.getValue());
        double max = Math.max(rangeMin.getValue(), rangeMax.getValue());
        Vec3d clientPosition = mc.player.getPos();
        Vec3d serverPosition = lastServerPosition == null ? clientPosition : lastServerPosition;
        Box serverPlayerBox = mc.player.getBoundingBox().offset(serverPosition.subtract(clientPosition));

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator()) continue;

            Vec3d targetPosition = player.getPos();
            double clientDistance = targetPosition.distanceTo(clientPosition);
            if (clientDistance < min || clientDistance > max) continue;

            double serverDistance = targetPosition.distanceTo(serverPosition);
            if (serverDistance > max) continue;

            // Evaluate both distances and the hitbox against the same target.
            if (serverDistance >= clientDistance
                    && !player.getBoundingBox().intersects(serverPlayerBox)) {
                return true;
            }
        }

        return false;
    }

    private boolean shouldFlushFor(Packet<?> packet) {
        if (flushOnEntityInteract.getValue() && packet instanceof PlayerInteractEntityC2SPacket) {
            return true;
        }
        if (flushOnBlockInteract.getValue() && packet instanceof PlayerInteractBlockC2SPacket) {
            return true;
        }
        return flushOnAction.getValue()
                && (packet instanceof PlayerActionC2SPacket || packet instanceof ClickSlotC2SPacket
                || packet instanceof PlayerInteractItemC2SPacket);
    }

    private long chooseDelay() {
        int min = Math.min(minDelay.getValue(), maxDelay.getValue());
        int max = Math.max(minDelay.getValue(), maxDelay.getValue());
        if (min == max) return min;
        return ThreadLocalRandom.current().nextLong(min, (long) max + 1L);
    }

    private synchronized void flush() {
        if (flushing || delayedPackets.isEmpty()) return;
        flushing = true;

        if (mc.getNetworkHandler() == null) {
            delayedPackets.clear();
            if (mc.player != null) lastServerPosition = mc.player.getPos();
            finishFlush();
            return;
        }

        try {
            Packet<?> packet;
            while ((packet = delayedPackets.poll()) != null) {
                sendPacketSilent(packet);
            }
        } finally {
            if (mc.player != null) lastServerPosition = mc.player.getPos();
            finishFlush();
        }
    }

    private void finishFlush() {
        flushing = false;
        burstStartedAt = 0L;
        activeDelay = 0L;
        recoilUntil = System.currentTimeMillis() + recoilTime.getValue();
    }

    public enum Mode {
        Constant,
        Dynamic
    }
}
