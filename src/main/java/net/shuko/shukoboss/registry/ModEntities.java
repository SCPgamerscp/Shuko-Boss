package net.shuko.shukoboss.registry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.FoxfireProjectile;
import net.shuko.shukoboss.entity.HyakkiArrayEntity;
import net.shuko.shukoboss.entity.MoonlightSlashProjectile;
import net.shuko.shukoboss.entity.SakePuddleEntity;
import net.shuko.shukoboss.entity.ShukoArrow;
import net.shuko.shukoboss.entity.ShukoCloneEntity;
import net.shuko.shukoboss.entity.ShukoEntity;
import net.shuko.shukoboss.entity.ToriiLaserEntity;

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

    /** Ground-hugging crescent slash wave fired during "妖酒・月華斬り". */
    public static final RegistryObject<EntityType<MoonlightSlashProjectile>> MOONLIGHT_SLASH = ENTITIES.register("moonlight_slash",
            () -> EntityType.Builder.<MoonlightSlashProjectile>of(MoonlightSlashProjectile::new, MobCategory.MISC)
                    .sized(2.6F, 1.2F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .build(ShukoBoss.id("moonlight_slash").toString()));

    /** 4-block sake puddle that slows and detonates into a blue foxfire pillar ("酒溜まり → 狐火起爆"). */
    public static final RegistryObject<EntityType<SakePuddleEntity>> SAKE_PUDDLE = ENTITIES.register("sake_puddle",
            () -> EntityType.Builder.<SakePuddleEntity>of(SakePuddleEntity::new, MobCategory.MISC)
                    .sized(8.0F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .fireImmune()
                    .build(ShukoBoss.id("sake_puddle").toString()));

    /** Floating red Torii gate firing piercing foxfire lasers ("鳥居の結界・狐火レーザー"). */
    public static final RegistryObject<EntityType<ToriiLaserEntity>> TORII_LASER = ENTITIES.register("torii_laser",
            () -> EntityType.Builder.<ToriiLaserEntity>of(ToriiLaserEntity::new, MobCategory.MISC)
                    .sized(2.0F, 2.8F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build(ShukoBoss.id("torii_laser").toString()));

    /** Semi-transparent shadow clone with 40 HP firing homing bow barrages ("妖狐の影分身"). */
    public static final RegistryObject<EntityType<ShukoCloneEntity>> SHUKO_CLONE = ENTITIES.register("shuko_clone",
            () -> EntityType.Builder.of(ShukoCloneEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build(ShukoBoss.id("shuko_clone").toString()));

    /** Final-phase 15-block rotating foxfire barrage ring & lightning controller ("神社の大宴会・百鬼狐火陣"). */
    public static final RegistryObject<EntityType<HyakkiArrayEntity>> HYAKKI_ARRAY = ENTITIES.register("hyakki_array",
            () -> EntityType.Builder.<HyakkiArrayEntity>of(HyakkiArrayEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build(ShukoBoss.id("hyakki_array").toString()));

    private ModEntities() {
    }
}
