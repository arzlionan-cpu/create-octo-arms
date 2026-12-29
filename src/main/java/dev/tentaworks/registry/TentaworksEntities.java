package dev.tentaworks.registry;

import dev.tentaworks.TentaworksIds;
import dev.tentaworks.rig.Carrier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TentaworksEntities {
    private static final DeferredRegister<EntityType<?>> REGISTER = DeferredRegister.create(Registries.ENTITY_TYPE, TentaworksIds.MOD_ID);

    /** What a held player rides ({@link Carrier}). */
    public static final DeferredHolder<EntityType<?>, EntityType<Carrier>> CARRIER = REGISTER.register(TentaworksIds.CARRIER,
            () -> EntityType.Builder.<Carrier>of(Carrier::new, MobCategory.MISC).sized(0.0F, 0.0F).clientTrackingRange(10)
                    .updateInterval(1).fireImmune().noSummon().build(TentaworksIds.CARRIER));

    private TentaworksEntities() {
    }

    public static void register(IEventBus modBus) {
        REGISTER.register(modBus);
    }
}
