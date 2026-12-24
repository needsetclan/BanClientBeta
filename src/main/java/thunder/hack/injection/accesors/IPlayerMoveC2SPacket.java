package thunder.hack.injection.accesors;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerMoveC2SPacket.class)
public interface IPlayerMoveC2SPacket {
    @Accessor("x")
    double getX();

    @Accessor("z")
    double getZ();

    @Mutable
    @Accessor("x")
    void setX(double x);

    @Mutable
    @Accessor("z")
    void setZ(double z);

    @Mutable
    @Accessor("onGround")
    void setOnGround(boolean onGround);

    @Mutable
    @Accessor("y")
    void setY(double y);
}