package dev.tentaworks.client;

import dev.tentaworks.network.GrapplePacket;
import dev.tentaworks.rig.RigAir;
import dev.tentaworks.rig.RigState;
import dev.tentaworks.rig.TentacleRigItem;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The Grapple (the Grapple key, unbound by default; Controls lets you change it). A press fires a tentacle at the block in
 * sight within Grip reach, and the wearer is pulled toward it for as long as the key is held: a Falling move, so the Rig
 * catches the block on arrival like any other. The server only charges the Air of each shot (rig/Grapple).
 */
public final class GrappleClient {
    /** Longest one pull lasts, ticks; a new press is needed after it. */
    private static final int MAX_TICKS = 60;
    /** Blocks from the anchor at which the pull ends, so the tentacles catch the block. */
    private static final double ARRIVED = 1.2;
    /** The pull's speed against the wearer's walking speed: a sprint is 1.3, so the pull is faster than running. */
    private static final double PULL_FACTOR = 1.5;
    @Nullable
    private static Vec3 anchor;
    private static int ticks;

    private GrappleClient() {
    }

    /** A press: fire at the block in sight if the Rig is active, has Air and is not worn out. */
    public static void press(LocalPlayer player, RigState state) {
        end();
        if (state == RigState.STOWED || TentacleRigItem.wornOut(RigAir.worn(player)) || !RigAir.has(player)
                || ActuatorClient.get(player).holding()) return;
        Vec3 eye = player.getEyePosition();
        Vec3 far = eye.add(player.getViewVector(1.0F).scale(TentacleRigItem.reach(player)));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        anchor = hit.getLocation();
        PacketDistributor.sendToServer(new GrapplePacket(anchor));
    }

    /** This tick's pull toward the anchor, at most {@code step} x {@link #PULL_FACTOR} blocks, or null when no pull runs. */
    @Nullable
    public static Vec3 pull(LocalPlayer player, Vec3 body, double step) {
        if (anchor == null) return null;
        Vec3 to = anchor.subtract(body);
        double d = to.length();
        ticks++;
        if (d < ARRIVED || ticks > MAX_TICKS || !TentaworksKeys.GRAPPLE.isDown() || !RigAir.has(player)
                || TentacleRigItem.wornOut(RigAir.worn(player))) {
            end();
            return null;
        }
        return to.scale(Math.min(step * PULL_FACTOR, d) / d);
    }

    /** The pull is over (the key let go, the Rig stowed, or the anchor reached). */
    public static void end() {
        anchor = null;
        ticks = 0;
    }
}
