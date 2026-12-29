package dev.tentaworks.rig;

import dev.tentaworks.registry.TentaworksEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;

/**
 * What a held player rides (adr/0008). A player's position is their client's, so the server cannot keep them at the hold point
 * as it does a mob: they ride this entity, which only the server moves, and stay free to look, attack and use items. It has
 * no size and no model, so nothing can hit, aim at or use it, it is never saved, and it is gone once nobody is carried on it.
 */
public final class Carrier extends Entity {
    /** Client ticks a new position is reached in, so the rider does not stutter between the server's. */
    private static final int LERP_STEPS = 2;

    private Vec3 lerpTarget = Vec3.ZERO;
    private int lerpSteps;
    private boolean released;

    public Carrier(EntityType<? extends Carrier> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** Puts {@code player} on a new Carrier where they are, or null when something refuses the ride. */
    static Carrier take(ServerPlayer player) {
        if (player.isSleeping()) player.stopSleepingInBed(true, true);
        Carrier carrier = new Carrier(TentaworksEntities.CARRIER.get(), player.level());
        carrier.setPos(player.position());
        if (!player.level().addFreshEntity(carrier)) return null;
        if (!player.startRiding(carrier, true)) {
            carrier.discard();
            return null;
        }
        return carrier;
    }

    /** Carries the rider to {@code feet}. */
    void move(Vec3 feet) {
        setPos(feet);
        for (Entity rider : getPassengers()) positionRider(rider);
    }

    /** Whether the hold has ended, so the rider may get off. */
    boolean released() {
        return released;
    }

    /**
     * Lets the rider off where they are and goes. The rider's client is told at once, in this order: they ride nothing, and
     * where they stand. A velocity given to them afterwards (a Throw) then arrives last and is not overwritten.
     */
    void drop() {
        if (released) return;
        released = true;
        for (Entity rider : getPassengers()) {
            rider.stopRiding();
            if (rider instanceof ServerPlayer player && player.getVehicle() != this && player.isAlive() && !player.hasDisconnected()) {
                player.connection.send(new ClientboundSetPassengersPacket(this));
                player.connection.teleport(getX(), getY(), getZ(), player.getYRot(), player.getXRot());
            }
        }
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (getPassengers().isEmpty() || !Grab.carries(this)) drop();
        } else if (lerpSteps > 0) {
            setPos(position().lerp(lerpTarget, 1.0 / lerpSteps));
            lerpSteps--;
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpTarget = new Vec3(x, y, z);
        lerpSteps = LERP_STEPS;
    }

    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction move) {
        if (hasPassenger(rider)) move.accept(rider, getX(), getY(), getZ());
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return position();
    }

    /** A carried player stands, not sits. */
    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean canBeRiddenUnderFluidType(FluidType type, Entity rider) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean saveAsPassenger(CompoundTag tag) {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
