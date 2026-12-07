package net.shuko.shukoboss.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.client.model.ShukoModelConfig;
import net.shuko.shukoboss.client.renderer.FoxfireRenderer;
import net.shuko.shukoboss.client.renderer.ShukoArrowRenderer;
import net.shuko.shukoboss.client.renderer.ShukoRenderer;
import net.shuko.shukoboss.client.sound.ShukoMusicManager;
import net.shuko.shukoboss.registry.ModEntities;

/**
 * Client-only event subscribers.
 */
public final class ClientEvents {
    private ClientEvents() {
    }

    @Mod.EventBusSubscriber(modid = ShukoBoss.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.SHUKO.get(), ShukoRenderer::new);
            event.registerEntityRenderer(ModEntities.SHUKO_ARROW.get(), ShukoArrowRenderer::new);
            event.registerEntityRenderer(ModEntities.FOXFIRE.get(), FoxfireRenderer::new);
        }

        @SubscribeEvent
        public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new ShukoModelConfig.Loader());
        }
    }

    @Mod.EventBusSubscriber(modid = ShukoBoss.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                ShukoMusicManager.tick();
            }
        }
    }
}
