package net.shuko.shukoboss.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.shuko.shukoboss.ShukoBoss;

import javax.annotation.Nullable;

/**
 * Data-driven damage types (see data/shuko_boss/damage_type and the vanilla damage type tags).
 */
public final class ModDamageTypes {
    /** 全体攻撃 : spirit blast, bypasses shields while respecting armor & enchantments. */
    public static final ResourceKey<DamageType> SHUKO_SPIRIT = key("shuko_spirit");
    /** 狐火 : fire projectile; tagged is_fire so Fire Resistance blocks it. */
    public static final ResourceKey<DamageType> FOXFIRE = key("foxfire");

    private ModDamageTypes() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ShukoBoss.id(name));
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> key, @Nullable Entity direct, @Nullable Entity causing) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), direct, causing);
    }
}
