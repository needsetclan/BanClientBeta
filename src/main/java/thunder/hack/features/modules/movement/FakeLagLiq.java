package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;
import thunder.hack.events.impl.EventTick;
import thunder.hack.events.impl.PacketEvent;
import thunder.hack.features.modules.Module;
import thunder.hack.setting.Setting;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

/**
 * FakeLag behavior adapted for ThunderHack's packet event system.
 * Delays movement packets and flushes them on configured interactions,
 * server corrections, unsafe movement states, or the configured timeout.
 */
public class FakeLagLiq extends Module {
    public FakeLagLiq() {
        super("FakeLagLiq", Category.MOVEMENT);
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

    private final Queue<Packet<?>> delayedPackets = new ConcurrentLinkedQueue<>();
    private long burstStartedAt;
    private long activeDelay;
    private long recoilUntil;
    private boolean flushing;

    @Override
    public void onEnable() {
        delayedPackets.clear();
        burstStartedAt = 0L;
        activeDelay = 0L;
        recoilUntil = 0L;
        flushing = false;
    }

    @Override
    public void onDisable() {
        flush();
    }

    @Override
    public void onLogout() {
        delayedPackets.clear();
        burstStartedAt = 0L;
        activeDelay = 0L;
        recoilUntil = 0L;
        flushing = false;
    }

    @Override
    public String getDisplayInfo() {
        return Integer.toString(delayedPackets.size());
    }

    @EventHandler
    public synchronized void onPacketSend(PacketEvent.Send event) {
        if (fullNullCheck()) return;

        Packet<?> packet = event.getPacket();
        if (packet instanceof PlayerMoveC2SPacket) {
            if (System.currentTimeMillis() < recoilUntil || !shouldLag()) {
                flush();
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
            return;
        }

        if (shouldFlushFor(packet)) {
            flush();
        }
    }

    @EventHandler
    public synchronized void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket
                || event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            flush();
        }
    }

    @EventHandler
    public synchronized void onTick(EventTick event) {
        if (delayedPackets.isEmpty()) return;

        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null
                || mc.currentScreen != null || mc.player.isUsingItem()
                || mc.player.isTouchingWater() || mc.player.isInLava()
                || !shouldLag()) {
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

        PlayerEntity closest = null;
        double closestDistance = Double.MAX_VALUE;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator()) continue;
            double distance = mc.player.distanceTo(player);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = player;
            }
        }

        if (closest == null) return false;

        double min = Math.min(rangeMin.getValue(), rangeMax.getValue());
        double max = Math.max(rangeMin.getValue(), rangeMax.getValue());
        if (closestDistance < min || closestDistance > max) return false;

        Vec3d velocity = mc.player.getVelocity();
        if (velocity.lengthSquared() < 0.0025) return false;

        Vec3d awayFromTarget = mc.player.getPos().subtract(closest.getPos()).normalize();
        return velocity.normalize().dotProduct(awayFromTarget) > 0.05;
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
            finishFlush();
            return;
        }

        try {
            Packet<?> packet;
            while ((packet = delayedPackets.poll()) != null) {
                sendPacketSilent(packet);
            }
        } finally {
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
