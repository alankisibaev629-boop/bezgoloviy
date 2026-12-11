package com.bezgolovy;

import net.minecraft.client.renderer.entity.BipedRenderer;
import net.minecraft.client.renderer.entity.EntityRendererManager;
import net.minecraft.client.renderer.entity.model.BipedModel;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = Bezgolovy.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        RenderingRegistry.registerEntityRenderingHandler(Bezgolovy.HEADLESS.get(), Renderer::new);
    }

    static class Model extends BipedModel<HeadlessEntity> {
        Model() {
            super(0.0F, 0.0F, 64, 64);
            head.visible = false;
            hat.visible = false;
        }
    }

    static class Renderer extends BipedRenderer<HeadlessEntity, Model> {
        private static final ResourceLocation TEXTURE =
                new ResourceLocation(Bezgolovy.ID, "textures/entity/headless.png");

        Renderer(EntityRendererManager manager) {
            super(manager, new Model(), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(HeadlessEntity entity) {
            return TEXTURE;
        }
    }
}
