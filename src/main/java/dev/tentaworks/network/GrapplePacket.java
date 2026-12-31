package dev.tentaworks.network;

import dev.tentaworks.TentaworksIds;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Wearer -> server: the Grapple fired at {@code anchor}, a block in sight (see rig/Grapple). Charges the Air of the shot. */
public record GrapplePacket(Vec3 anchor) implements CustomPacketPayload {
    public static final Type<GrapplePacket> TYPE = new Type<>(TentaworksIds.id("grapple"));
    public static final StreamCodec<FriendlyByteBuf, GrapplePacket> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> buf.writeVec3(p.anchor),
            buf -> new GrapplePacket(buf.readVec3()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
