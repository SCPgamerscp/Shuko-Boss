package net.shuko.shukoboss.registry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.FoxfireProjectile;
import net.shuko.shukoboss.entity.ShukoArrow;
import net.shuko.shukoboss.entity.ShukoEntity;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ShukoBoss.MOD_ID);

    /** The boss. Same hitbox as a player (0.6 x 1.8). */
    public static final RegistryObject<EntityType<ShukoEntity>> SHUKO = ENTITIES.register("shuko",
            () -> EntityType.Builder.of(ShukoEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build(ShukoBoss.id("shuko").toString()));

    /** Homing barrage arrow. */
    public static final RegistryObject<EntityType<ShukoArrow>> SHUKO_ARROW = ENTITIES.register("shuko_arrow",
            () -> EntityType.Builder.<ShukoArrow>of(ShukoArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(ShukoBoss.id("shuko_arrow").toString()));

    /** Foxfire falling during the "狐火の雨" attack. */
    public static final RegistryObject<EntityType<FoxfireProjectile>> FOXFIRE = ENTITIES.register("foxfire",
            () -> EntityType.Builder.<FoxfireProjectile>of(FoxfireProjectile::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .build(ShukoBoss.id("foxfire").toString()));

    private ModEntities() {
    }
}
