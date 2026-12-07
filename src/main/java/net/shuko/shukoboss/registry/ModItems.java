package net.shuko.shukoboss.registry;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.item.FoxSacredSakeItem;
import net.shuko.shukoboss.item.SpecialInariSushiItem;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ShukoBoss.MOD_ID);

    /** 10 minutes of Inari's Blessing. */
    public static final int INARI_BLESSING_TICKS = 12000;

    /** Same nutrition / saturation as cooked beef (steak): 8 hunger, 12.8 saturation. */
    public static final FoodProperties SPECIAL_INARI_SUSHI_FOOD = new FoodProperties.Builder()
            .nutrition(8)
            .saturationMod(0.8F)
            .effect(() -> new MobEffectInstance(ModEffects.INARI_BLESSING.get(), INARI_BLESSING_TICKS, 0), 1.0F)
            .build();

    /** 狐の御神酒 : dropped by vanilla foxes, right-click to summon Shuko. */
    public static final RegistryObject<Item> FOX_SACRED_SAKE = ITEMS.register("fox_sacred_sake",
            () -> new FoxSacredSakeItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    /** 特製稲荷寿司 : boss reward. */
    public static final RegistryObject<Item> SPECIAL_INARI_SUSHI = ITEMS.register("special_inari_sushi",
            () -> new SpecialInariSushiItem(new Item.Properties().food(SPECIAL_INARI_SUSHI_FOOD).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> SHUKO_SPAWN_EGG = ITEMS.register("shuko_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.SHUKO, 0xEEBA5C, 0xC81C28, new Item.Properties()));

    private ModItems() {
    }
}
