package dev.tentaworks.rig;

import dev.tentaworks.config.TentaworksConfig;
import dev.tentaworks.network.ActuatorFxPacket;
import dev.tentaworks.registry.TentaworksAttachments;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Impact of a Thrown entity (CONTEXT: Impact), server side. Each tick after the Throw: the first time it slams into a block
 * (a collision, at the speed it had into that surface the tick before) or touches a living entity (at its full speed), Impact
 * damage ({@link #damage}) goes once to it and to every living entity its box touches, as the thrower's own damage; a player
 * only where the thrower may harm them (PvP), and its trackers hear of it ({@link ActuatorFxPacket} IMPACT) when it was at least
 * {@code impact.minSpeed} fast. It stays Thrown until it comes to rest (on the ground or in a liquid and nearly
 * still, or after {@value #MAX_TICKS} ticks), then {@value RigEvents#THROW_DISTANCE} fires with the horizontal distance from
 * where it was thrown. A thrown player is moved by their own client, which tells the server neither their velocity nor what
 * they hit: both are read from where they went.
 */
public final class Impact {
    static final int MAX_TICKS = 200;
    private static final double REST_SPEED = 0.05;
    private static final double TOUCH = 0.1;
    /** How far into the blocks ahead a player's box is tried, to tell that they are stopped by them. */
    private static final double PROBE = 0.05;
    /** A player's velocity is read as this component or more before blocks that way count as hit. */
    private static final double PROBE_SPEED = 0.2;
    /** A player that moved farther than this in a tick was teleported, not thrown, blocks. */
    private static final double JUMP = 10.0;
    /** Ticks a player must lie still to be at rest, and how old the flight must be: their first moves arrive late. */
    private static final int REST_TICKS = 3, REST_AGE = 10;
    private static final Map<Entity, Flight> FLYING = new IdentityHashMap<>();

    private static final class Flight {
        int age;
        int still;
        Vec3 last;
        Vec3 at;

        Flight(Vec3 velocity, Vec3 at) {
            last = velocity;
            this.at = at;
        }
    }

    private Impact() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> FLYING.clear());
    }

    /** {@code entity} was just flung with {@code velocity} by {@code thrower}: its Impact is armed. */
    public static void thrown(ServerPlayer thrower, Entity entity, Vec3 velocity) {
        entity.setData(TentaworksAttachments.THROWN, new Thrown(thrower.getUUID(), entity.position(), velocity.length(), true));
        FLYING.put(entity, new Flight(velocity, entity.position()));
    }

    /** Impact damage at {@code speed} (blocks per tick): (speed − min) × per speed, between 0 and {@code cap}. */
    public static float damage(double speed, double minSpeed, double perSpeed, double cap) {
        return (float) Mth.clamp((speed - minSpeed) * perSpeed, 0, cap);
    }

    public static float damage(double speed) {
        return damage(speed, TentaworksConfig.value(TentaworksConfig.IMPACT_MIN_SPEED), TentaworksConfig.value(TentaworksConfig.IMPACT_DAMAGE_PER_SPEED),
                TentaworksConfig.value(TentaworksConfig.IMPACT_CAP));
    }

    /** The speed a collision this tick hit with: the part of last tick's velocity into the surfaces it met. */
    public static double intoSurface(Vec3 last, boolean horizontal, boolean vertical) {
        double h = horizontal ? last.horizontalDistanceSqr() : 0, v = vertical ? last.y * last.y : 0;
        return Math.sqrt(h + v);
    }

    private static void tick(MinecraftServer server) {
        if (FLYING.isEmpty()) return;
        for (Map.Entry<Entity, Flight> en : new ArrayList<>(FLYING.entrySet())) {
            Entity e = en.getKey();
            Flight f = en.getValue();
            Thrown t = e.getExistingDataOrNull(TentaworksAttachments.THROWN);
            if (t == null) {
                FLYING.remove(e);
                continue;
            }
            ServerPlayer thrower = server.getPlayerList().getPlayer(t.thrower());
            if (e.isRemoved() || !e.isAlive()) {
                land(e, t, thrower);
                continue;
            }
            f.age++;
            boolean player = e instanceof ServerPlayer;
            Vec3 v = player ? e.position().subtract(f.at) : e.getDeltaMovement();
            f.at = e.position();
            if (player && v.lengthSqr() > JUMP * JUMP) {
                land(e, t, thrower);
                continue;
            }
            // no move packet from a player's client this tick says nothing about their velocity
            boolean moved = !player || v.lengthSqr() > 1.0E-6;
            boolean horizontal = player ? blocked(e, f.last.x, 0, 0) || blocked(e, 0, 0, f.last.z) : e.horizontalCollision;
            boolean vertical = player ? blocked(e, 0, f.last.y, 0) : e.verticalCollision;
            // so that a later knockback starts from how they really move, not from the throw
            if (player && moved) e.setDeltaMovement(v);
            if (t.armed()) {
                List<LivingEntity> touched = e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(TOUCH),
                        o -> o != e && o != thrower && o.isAlive() && !o.isSpectator());
                double speed = !touched.isEmpty() ? f.last.length() : intoSurface(f.last, horizontal, vertical);
                if (!touched.isEmpty() || horizontal || vertical) {
                    Vec3 keep = !player ? e.getDeltaMovement() : new Vec3(horizontal ? 0 : (moved ? v : f.last).x,
                            vertical ? 0 : (moved ? v : f.last).y, horizontal ? 0 : (moved ? v : f.last).z);
                    hit(e, thrower, touched, damage(speed), keep);
                    if (speed >= TentaworksConfig.value(TentaworksConfig.IMPACT_MIN_SPEED))
                        PacketDistributor.sendToPlayersTrackingEntity(e, ActuatorFxPacket.impact(e.getId(), e.getBoundingBox().getCenter(), speed));
                    t = t.disarmed();
                }
            }
            if (moved) f.last = v;
            boolean rest = (e.onGround() || e.isInLiquid()) && v.horizontalDistance() < REST_SPEED;
            if (player) {
                f.still = rest ? f.still + 1 : 0;
                rest = f.still >= REST_TICKS && f.age > REST_AGE;
            }
            if (f.age > MAX_TICKS || rest) {
                land(e, t, thrower);
                continue;
            }
            e.setData(TentaworksAttachments.THROWN, t.withSpeed(v.length()));
        }
    }

    /** Whether blocks stand right against {@code e}'s box the way it was going along one axis. */
    private static boolean blocked(Entity e, double x, double y, double z) {
        double speed = x + y + z;
        if (Math.abs(speed) < PROBE_SPEED) return false;
        return !e.level().noCollision(e, e.getBoundingBox().move(Math.signum(x) * PROBE, Math.signum(y) * PROBE, Math.signum(z) * PROBE));
    }

    private static void hit(Entity e, @Nullable ServerPlayer thrower, List<LivingEntity> touched, float damage, Vec3 keep) {
        if (thrower != null) RigEvents.fire(thrower, RigEvents.IMPACT, damage);
        if (damage <= 0) return;
        if (e instanceof LivingEntity self) {
            self.hurt(ImpactDamage.source(e.level(), null, thrower), damage);
            // its own Impact has no source position, so vanilla's knockback would shove it a random way off the wall
            self.setDeltaMovement(keep);
        }
        for (LivingEntity o : touched) {
            if (o instanceof Player p && (thrower == null || !thrower.canHarmPlayer(p))) continue;
            o.hurt(ImpactDamage.source(e.level(), e, thrower), damage);
        }
    }

    private static void land(Entity e, Thrown t, @Nullable ServerPlayer thrower) {
        FLYING.remove(e);
        e.removeData(TentaworksAttachments.THROWN);
        if (thrower != null) RigEvents.fire(thrower, RigEvents.THROW_DISTANCE, e.position().subtract(t.start()).horizontalDistance());
    }
}
