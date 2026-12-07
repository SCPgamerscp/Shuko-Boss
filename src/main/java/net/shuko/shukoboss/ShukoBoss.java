package net.shuko.shukoboss;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.shuko.shukoboss.entity.ShukoCloneEntity;
import net.shuko.shukoboss.entity.ShukoEntity;
import net.shuko.shukoboss.event.CommonEvents;
import net.shuko.shukoboss.registry.ModCreativeTabs;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;
import net.shuko.shukoboss.registry.ModItems;
import net.shuko.shukoboss.registry.ModSounds;
import org.slf4j.Logger;

/**
 * 酒狐ボス (Shuko Boss) - main mod entry point.
 */
@Mod(ShukoBoss.MOD_ID)
public class ShukoBoss {
    public static final String MOD_ID = "shuko_boss";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ShukoBoss() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModSounds.SOUNDS.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);

        modBus.addListener(this::onEntityAttributes);

        MinecraftForge.EVENT_BUS.register(new CommonEvents());
    }

    private void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.SHUKO.get(), ShukoEntity.createAttributes().build());
        event.put(ModEntities.SHUKO_CLONE.get(), ShukoCloneEntity.createAttributes().build());
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
