package thunder.hack.features.modules.movement;

import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import thunder.hack.events.impl.EventTick;
import thunder.hack.events.impl.PacketEvent;
import thunder.hack.features.modules.Module;
import thunder.hack.setting.Setting;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Delays outgoing movement packets, based on the configurable delay model.
 * Non-movement actions and server corrections flush the queue to preserve packet order.
 */
public class FakeLagLiq extends Module {
    public FakeLagLiq() {
        super("FakeLagLiq", Category.MOVEMENT);
    }

    private final Setting<Mode> mode = new Setting<>("Mode", Mode.Dynamic);
    private final Setting<Integer> minDelay = new Setting<>("MinDelay", 300, 50, 2000);
    private final Setting<Integer> maxDelay = new Setting<>("MaxDelay", 600, 50, 2000);
    private final Setting<Boolean> flushOnAction = new Setting<>("FlushOnAction", true);
    private final Setting<Boolean> flushOnCorrection = new Setting<>("FlushOnCorrection", true);
    private final Setting<Integer> maxPackets = new Setting<>("MaxPackets", 500, 20, 2000);

    private final Queue<Packet<?>> delayedPackets = new ConcurrentLinkedQueue<>();
    private volatile long burstStartedAt;
    private volatile long activeDelay;
    private final AtomicBoolean flushing = new AtomicBoolean(false);

    @Override
    public void onEnable() {
        delayedPackets.clear();
        burstStartedAt = 0L;
        activeDelay = 0L;
        flushing.set(false);
    }

    @Override
    public void onDisable() {
        flush();
    }

    @Override
    public String getDisplayInfo() {
        return Integer.toString(delayedPackets.size());
    }

    @EventHandler
    public void onPacketSend(PacketEvent.Send event) {
        if (flushing.get() || fullNullCheck()) return;

        Packet<?> packet = event.getPacket();
        if (packet instanceof PlayerMoveC2SPacket) {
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

        // Keep interactions, inventory actions, chat and keep-alives ordered
        // relative to the movement stream instead of delaying them behind it.
        if (flushOnAction.getValue() && !delayedPackets.isEmpty()) {
            flush();
        }
    }

    @EventHandler
    public void onPacketReceive(PacketEvent.Receive event) {
        if (delayedPackets.isEmpty() || !flushOnCorrection.getValue()) return;

        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket
                || event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            flush();
        }
    }

    @EventHandler
    public void onTick(EventTick event) {
        if (delayedPackets.isEmpty()) return;

        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null
                || mc.currentScreen != null || mc.player.isUsingItem()
                || mc.player.isTouchingWater() || mc.player.isInLava()) {
            flush();
            return;
        }

        if (System.currentTimeMillis() - burstStartedAt >= activeDelay) {
            flush();
        }
    }

    private long chooseDelay() {
        int min = Math.min(minDelay.getValue(), maxDelay.getValue());
        int max = Math.max(minDelay.getValue(), maxDelay.getValue());
        if (mode.getValue() == Mode.Constant || min == max) return max;
        return ThreadLocalRandom.current().nextLong(min, (long) max + 1L);
    }

    private void flush() {
        if (delayedPackets.isEmpty() || !flushing.compareAndSet(false, true)) return;
        if (mc.getNetworkHandler() == null) {
            delayedPackets.clear();
            flushing.set(false);
            burstStartedAt = 0L;
            activeDelay = 0L;
            return;
        }

        try {
            Packet<?> packet;
            while ((packet = delayedPackets.poll()) != null) {
                sendPacketSilent(packet);
            }
        } finally {
            flushing.set(false);
            burstStartedAt = 0L;
            activeDelay = 0L;
        }
    }

    public enum Mode {
        Constant,
        Dynamic
    }
}
