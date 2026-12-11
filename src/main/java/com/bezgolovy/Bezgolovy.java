package com.bezgolovy;

import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.EntityType;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

@Mod(Bezgolovy.ID)
public class Bezgolovy {
    public static final String ID = "bezgolovy";

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITIES, ID);

    public static final RegistryObject<EntityType<HeadlessEntity>> HEADLESS = ENTITIES.register("headless",
            () -> EntityType.Builder.<HeadlessEntity>of(HeadlessEntity::new, EntityClassification.MONSTER)
                    .sized(0.6F, 1.5F).clientTrackingRange(10).build("headless"));

    public static final ForgeConfigSpec CONFIG;
    public static final ForgeConfigSpec.BooleanValue BREAK_BEDS;
    public static final ForgeConfigSpec.IntValue MIN_DELAY;
    public static final ForgeConfigSpec.IntValue MAX_DELAY;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        BREAK_BEDS = b.comment("Может ли Безголовый ломать кровати").define("breakBeds", true);
        MIN_DELAY = b.comment("Мин. пауза между событиями, секунды").defineInRange("minDelay", 60, 10, 3600);
        MAX_DELAY = b.comment("Макс. пауза между событиями, секунды").defineInRange("maxDelay", 150, 10, 3600);
        CONFIG = b.build();
    }

    public Bezgolovy() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        bus.addListener(this::attributes);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CONFIG);
    }

    private void attributes(EntityAttributeCreationEvent e) {
        e.put(HEADLESS.get(), HeadlessEntity.attributes().build());
    }
}
