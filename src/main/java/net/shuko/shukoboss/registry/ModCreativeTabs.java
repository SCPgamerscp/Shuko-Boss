package net.shuko.shukoboss.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.shuko.shukoboss.ShukoBoss;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ShukoBoss.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.shuko_boss"))
                    .icon(() -> new ItemStack(ModItems.SPECIAL_INARI_SUSHI.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.FOX_SACRED_SAKE.get());
                        output.accept(ModItems.SPECIAL_INARI_SUSHI.get());
                        output.accept(ModItems.SHUKO_SPAWN_EGG.get());
                    })
                    .build());

    private ModCreativeTabs() {
    }
}
