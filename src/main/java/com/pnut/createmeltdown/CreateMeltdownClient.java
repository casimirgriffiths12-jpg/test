package com.pnut.createmeltdown;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import com.simibubi.create.content.contraptions.bearing.BearingRenderer;
import com.simibubi.create.content.contraptions.bearing.BearingVisual;
import com.pnut.createmeltdown.CreateMeltdown;
import com.pnut.createmeltdown.blockentity.TurbineBearingBlockEntity;

import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = CreateMeltdown.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = CreateMeltdown.MODID, value = Dist.CLIENT)
public class CreateMeltdownClient {
    public CreateMeltdownClient(ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs.
        // The config screen is accessed by going to the Mods screen > clicking on your mod > clicking on config.
        // Do not forget to add translations for your config options to the en_us.json file.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Some client setup code
        CreateMeltdown.LOGGER.info("HELLO FROM CLIENT SETUP");
        CreateMeltdown.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
        
        // Register Turbine Bearing renderer and visual
        event.enqueueWork(() -> {
            BlockEntityRenderers.register(CreateMeltdown.TURBINE_BEARING_ENTITY.get(), BearingRenderer::new);
            
            // Register visual factory for Flywheel (for bearing top rendering)
            // The visual handles both shaft and top rendering when Flywheel is active
            SimpleBlockEntityVisualizer.builder(CreateMeltdown.TURBINE_BEARING_ENTITY.get())
                .factory((context, blockEntity, partialTick) -> {
                    // Ensure blockEntity is the right type for proper lighting
                    if (blockEntity instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity && 
                        blockEntity instanceof com.simibubi.create.content.contraptions.bearing.IBearingBlockEntity) {
                        return new BearingVisual<>(context, blockEntity, partialTick);
                    }
                    return null;
                })
                .skipVanillaRender(be -> dev.engine_room.flywheel.api.visualization.VisualizationManager.supportsVisualization(be.getLevel()))
                .apply();
        });
    }
}
