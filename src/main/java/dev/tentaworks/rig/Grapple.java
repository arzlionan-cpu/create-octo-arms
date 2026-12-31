package dev.tentaworks.rig;

import dev.tentaworks.config.TentaworksConfig;
import dev.tentaworks.network.GrapplePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Server side of the Grapple (client: GrappleClient). A shot is charged {@code air.grapple} Air, once, and only at a block in
 * plain sight within Grip reach. The pull that follows is the wearer's own Falling motion, which the Rig takes as it takes
 * any other move: the server does not track it.
 */
public final class Grapple {
    /** Past the Grip reach, blocks: the slack the Rig gives its Grips. */
    private static final double SLACK = 1.0;
    /** How far past the anchor the sight line runs, blocks, so the block at the anchor is what gets hit. */
    private static final double PAST = 0.2;
    /** How far the block hit may be from the anchor, blocks. */
    private static final double NEAR = 0.5;

    private Grapple() {
    }

    public static void onFire(ServerPlayer player, GrapplePacket packet) {
        if (!player.isAlive() || player.isSpectator() || !TentacleRigItem.isWorn(player)
                || TentacleRigItem.wornOut(RigAir.worn(player)) || !RigAir.has(player) || Grab.holding(player)) return;
        Vec3 eye = player.getEyePosition();
        Vec3 anchor = packet.anchor();
        double reach = RigServer.reach(player) + SLACK;
        if (eye.distanceToSqr(anchor) > reach * reach || eye.distanceToSqr(anchor) < 1.0E-6) return;
        Vec3 past = anchor.add(anchor.subtract(eye).normalize().scale(PAST));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, past, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceToSqr(anchor) > NEAR * NEAR) return;
        RigAir.pay(player, TentaworksConfig.value(TentaworksConfig.AIR_GRAPPLE));
    }
}
