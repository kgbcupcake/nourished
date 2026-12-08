package dev.maire.nourished.core;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import dev.marie.framework.api.ApiStatus;
import dev.marie.framework.api.marieapi.MarieAPI;
import dev.marie.framework.api.marieapi.MarieAPIVersion;
import dev.marie.framework.api.marieapi.MarieAPIState;
import dev.marie.framework.color.ColorDefinition;
import dev.marie.framework.color.ColorKey;
import dev.marie.framework.color.ColorRegistry;
import dev.marie.framework.color.MarieColors;
import dev.marie.framework.data.MarieDataManager;
import dev.maire.nourished.api.impl.RegistrationPhase;
import dev.maire.nourished.core.book.NourishedBookItems;
import dev.maire.nourished.core.datapack.NourishedDatapackCallbacks;
import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.marie.framework.diagnostics.api.FailureCategory;
import dev.marie.framework.registry.MarieApiRegistries;
import dev.marie.framework.registry.RegistryLifecycleManager;
import dev.maire.nourished.core.context.NourishedContextBuilder;
import dev.maire.nourished.core.lifecycle.NourishedLifecycle;
import dev.marie.framework.core.MarieBootstrap;
import dev.marie.framework.compat.AutoCompatDiscovery;
import dev.marie.framework.compat.ModCompat;
import dev.maire.nourished.config.NourishedClientConfig;
import dev.maire.nourished.config.NourishedConfig;
import dev.maire.nourished.config.NourishedConfigLayoutMigration;
import dev.maire.nourished.config.NutritionalPanelConfig;
import dev.maire.nourished.config.MicroConfig;
import dev.maire.nourished.core.micro.MicroAttachment;
import dev.maire.nourished.core.micro.MicroDataLoader;
import dev.maire.nourished.core.micro.MicroHandler;
import dev.maire.nourished.client.config.NourishedConfigScreen;
import dev.maire.nourished.modules.activity_driven_nutrient.core.ActivityDrivenNutrientRegistry;
import dev.maire.nourished.modules.activity_driven_nutrient.core.ActivityTrackerIds;
import dev.maire.nourished.modules.activity_driven_nutrient.handler.ActivityDistanceTickListener;
import dev.maire.nourished.modules.activity_driven_nutrient.handler.ActivityModuleDispatcher;
import dev.maire.nourished.modules.activity_driven_nutrient.core.ActivityModuleRegistry;
import dev.maire.nourished.modules.activity_driven_nutrient.modules.CombatModule;
import dev.maire.nourished.modules.activity_driven_nutrient.modules.MiningModule;
import dev.maire.nourished.modules.activity_driven_nutrient.modules.SprintDecayModule;
import dev.maire.nourished.modules.activity_driven_nutrient.handler.StarvationModule;
import dev.maire.nourished.modules.activity_driven_nutrient.modules.SwimDecayModule;
import dev.marie.framework.tracking.TrackingAttachment;
import dev.marie.framework.tracking.TrackingData;
import dev.marie.framework.tracking.tracker.MarieTracking;
import dev.marie.framework.tracking.tracker.registry.TrackerRegistry;
import dev.maire.nourished.client.ClientEventRegistrar;
import dev.maire.nourished.core.diet.DietAttachment;
import dev.maire.nourished.core.diet.NourishedTrackingData;
import dev.maire.nourished.core.effect.EffectRegistry;
import dev.maire.nourished.core.nutrition.FoodNutritionRegistry;
import dev.maire.nourished.core.nutrition.NutrientExportResolver;
import dev.maire.nourished.core.nutrition.NutrientRegistry;
import dev.maire.nourished.command.NourishedCommand;
import dev.maire.nourished.config.validation.ColorsValidator;
import dev.maire.nourished.config.validation.EffectsValidator;
import dev.maire.nourished.config.validation.FoodOverridesValidator;
import dev.maire.nourished.config.validation.FoodValuesValidator;
import dev.maire.nourished.config.validation.LocksValidator;
import dev.maire.nourished.config.validation.NourishedConfigValidation;
import dev.maire.nourished.config.validation.NutrientsValidator;
import dev.maire.nourished.config.validation.RawFoodValidator;
import dev.maire.nourished.config.validation.ScannerSpecValidator;
import dev.maire.nourished.config.validation.SourceClassificationsValidator;
import dev.maire.nourished.core.handler.NourishedFoodTriggerHandler;
import dev.maire.nourished.core.handler.PlaceableFoodHandler;
import dev.maire.nourished.core.history.IntakeHistory;
import dev.maire.nourished.core.tagaudit.NourishedTagAuditContext;
import dev.maire.nourished.core.tagaudit.rules.NamespaceBiasRule;
import dev.maire.nourished.core.tagaudit.rules.TagInferenceMismatchRule;
import dev.maire.nourished.core.handler.NourishedGuideJoinHandler;
import dev.maire.nourished.core.handler.NourishedServerHandler;
import dev.maire.nourished.core.handler.NourishedTagsHandler;
import dev.maire.nourished.modules.RawFood.Gut.GutHealthAttachment;
import dev.maire.nourished.modules.RawFood.Gut.GutHealthRecoveryHandler;
import dev.maire.nourished.modules.RawFood.Gut.GutHealthTickHandler;
import dev.maire.nourished.modules.RawFood.handler.RawFoodPenaltyHandler;
import dev.maire.nourished.core.network.ModNetworking;
import dev.maire.nourished.datagen.NourishedDataGenerators;
import net.minecraft.core.registries.Registries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(Nourished.MODID)
@ApiStatus.Internal
public class Nourished {

    public static final String MODID = "nourished";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Nourished(IEventBus modEventBus, ModContainer modContainer) {
        // first, so crashes anywhere below are attributed to Nourished
        NourishedDiagnostics.register();
        NourishedConfigLayoutMigration.run();
        // Per-nutrient TOML sections are keyed off NutrientRegistry; load before building the spec.
        NutrientRegistry.loadDefinitions();
        NutrientRegistry.syncToValueRegistryUnfrozen();
        // ModCompat entries must exist before NourishedConfig builds compatCodeToggles/compatTagToggles.
        MarieBootstrap.attach(Nourished.MODID, modEventBus);
        ModCompat.initialize();
        NourishedConfig.register(modContainer);
        NourishedClientConfig.register(modContainer);
        NutritionalPanelConfig.register(modContainer);
        MicroConfig.register(modContainer);
        dev.maire.nourished.config.MicroClientConfig.register(modContainer);
        modEventBus.addListener(MicroConfig::onModConfigReloading);
        modEventBus.addListener(NourishedConfig::onModConfigLoading);
        modEventBus.addListener(NourishedConfig::onModConfigReloading);
        modEventBus.addListener(NourishedClientConfig::onModConfigLoading);
        modEventBus.addListener(NourishedClientConfig::onModConfigReloading);
        modEventBus.addListener(NutritionalPanelConfig::onModConfigLoading);
        modEventBus.addListener(NutritionalPanelConfig::onModConfigReloading);
        ActivityDrivenNutrientRegistry.registerSync();
        dev.maire.nourished.core.deficiency.DeficiencyConfig.registerSync();
        registerColorDefinitions();
        NourishedBookItems.register(modEventBus);

        NourishedLifecycle.register();
        NourishedContextBuilder.registerSlim();
        MarieAPI.registerExportResolver(
                "nourished_nutrients",
                Registries.ITEM,
                new NutrientExportResolver()
        );
        MarieAPI.registerSleepBonusEvaluator(new dev.maire.nourished.core.effect.SleepBonus());
        MarieAPI.registerConfigValidator(new NutrientsValidator());
        MarieAPI.registerConfigValidator(new ColorsValidator());
        MarieAPI.registerConfigValidator(new FoodOverridesValidator());
        MarieAPI.registerConfigValidator(new ScannerSpecValidator());
        MarieAPI.registerConfigValidator(new SourceClassificationsValidator());
        MarieAPI.registerConfigValidator(new EffectsValidator());
        MarieAPI.registerConfigValidator(new FoodValuesValidator());
        MarieAPI.registerConfigValidator(new LocksValidator());
        MarieAPI.registerConfigValidator(new RawFoodValidator());
        MarieAPI.registerTagRule(new TagInferenceMismatchRule());
        MarieAPI.registerTagRule(new NamespaceBiasRule());
        MarieAPI.registerTagAuditContext(Nourished.MODID, NourishedTagAuditContext.get());

        NeoForge.EVENT_BUS.register(new NourishedCommand());

        MarieDataManager.setCallbacks(new NourishedDatapackCallbacks());
        NeoForge.EVENT_BUS.addListener(MarieDataManager::registerReloadListener);

        NourishedKubeIntegration.register();
        FoodNutritionRegistry.init();
        TrackingData.setInstanceFactory(NourishedTrackingData::new);
        DietAttachment.register(modEventBus);
        GutHealthAttachment.register(modEventBus);
        MicroAttachment.register(modEventBus);
        dev.maire.nourished.core.deficiency.DeficiencyAttachment.register(modEventBus);
        dev.maire.nourished.core.deficiency.MalnourishedEffect.register(modEventBus);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                    (minecraft, parent) -> NourishedConfigScreen.create(parent));
            ClientEventRegistrar.register(modEventBus);
        }
        modEventBus.addListener(ModNetworking::register);
        modEventBus.addListener(NourishedDataGenerators::gatherData);
        NourishedFoodTriggerHandler.register(NeoForge.EVENT_BUS);
        PlaceableFoodHandler.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(NourishedTagsHandler::onTagsUpdated);
        NeoForge.EVENT_BUS.register(new NourishedServerHandler());
        NeoForge.EVENT_BUS.register(new RawFoodPenaltyHandler());
        NeoForge.EVENT_BUS.register(new GutHealthTickHandler());
        NeoForge.EVENT_BUS.register(new GutHealthRecoveryHandler());
        NeoForge.EVENT_BUS.register(new MicroHandler());
        NeoForge.EVENT_BUS.register(new dev.maire.nourished.core.deficiency.DeficiencyTracker());
        dev.maire.nourished.core.deficiency.DeficiencyPenalties.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(MicroDataLoader::onAddReloadListeners);
        ActivityModuleRegistry.register(new SprintDecayModule());
        ActivityModuleRegistry.register(new SwimDecayModule());
        ActivityModuleRegistry.register(new MiningModule());
        ActivityModuleRegistry.register(new CombatModule());
        NeoForge.EVENT_BUS.register(new ActivityModuleDispatcher());
        NeoForge.EVENT_BUS.register(new StarvationModule());
        NeoForge.EVENT_BUS.register(new ActivityDistanceTickListener());
        modEventBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class, event -> {
            event.enqueueWork(() -> {
                // Runs after MarieBootstrap.onCommonSetup → RegistryLifecycleManager.loadAll(), so
                // ColorRegistry and ActivityDrivenNutrientRegistry have both loaded from disk here.
                if (RegistrationPhase.run() > 0) {
                    registerColorDefinitions();
                }
                migrateNutrientColorKeys();
                dev.maire.nourished.client.colors.RetiredColorKeys.migrate();
                ActivityDrivenNutrientRegistry.migrateLegacyColorsToColorRegistry();
                dev.maire.nourished.config.NutrientOverrideStore.init(NourishedConfig.get());
                NourishedConfigValidation.runAfterInitialLoad();
                NutrientRegistry.syncAndFreeze();
                ModCompat.discoverUnknownMods();
                registerCalorieTracker();
                ActivityTrackerIds.registerAll();
                IntakeHistory.registerAll();
                LOGGER.info("[Nourished] Starting AutoCompatDiscovery...");
                try (var scope = MarieAPIState.openForDatapackReload()) {
                    AutoCompatDiscovery.discover();
                } catch (Exception e) {
                    LOGGER.error("[Nourished] AutoCompatDiscovery failed.", e);
                    NourishedDiagnostics.report(e, f -> f
                            .component("AutoCompatDiscovery")
                            .subsystem("compat")
                            .category(FailureCategory.COMPATIBILITY));
                }
                MarieApiRegistries.freezeValueTrackingOnlyRegistriesAfterCommonSetup();
                MarieAPIState.close();
            });
        });
        NeoForge.EVENT_BUS.register(new NourishedGuideJoinHandler());
        TrackingAttachment.logAllValueNbtPaths();
        LOGGER.info("[Nourished] Calories NBT path: {}", TrackingAttachment.getTotalNbtPath());
        LOGGER.info("[Nourished] API v{} ready — {} nutrients, {} effects, {} compat entries registered.",
                MarieAPIVersion.VERSION,
                NutrientRegistry.getAll().size(),
                EffectRegistry.getAll().size(),
                ModCompat.getAllEntries().size());
        LOGGER.info("Nourished loaded.");
    }

    /**
     * Re-runs the mod-init registrations MarieLib's {@code TrackerRegistry}/
     * {@code ColorDefinitionRegistry} wipe on every {@code /reload}, so calorie history and custom
     * colors survive it. Called from {@code MarieContext.reloadBroadcastHook()} via
     * {@link dev.maire.nourished.core.reload.NourishedReloadHelper#reregisterAndBroadcast}.
     */
    public static void reregisterReloadableDefinitions() {
        if (!MarieAPIState.isRegistrationAllowed()) {
            LOGGER.warn("[Nourished] reregisterReloadableDefinitions() called while the registration "
                    + "window is closed; skipping instead of crashing. This indicates a call-site bug.");
            return;
        }
        registerColorDefinitions();
        registerCalorieTracker();
        ActivityTrackerIds.registerAll();
        IntakeHistory.registerAll();
    }

    /**
     * Registers the calorie history {@link dev.marie.framework.tracking.tracker.definition.TrackerDefinition}
     * with MarieLib's tracker system. Called at mod init and again from
     * {@link #reregisterReloadableDefinitions()} on every reload.
     */
    private static void registerCalorieTracker() {
        // today's total lives on this tracker too, so it stays registered with history off (1 day kept, never shown)
        NourishedConfig c = NourishedConfig.get();
        if (c.enableCalorieTracking()) {
            MarieTracking.registerTracker(dev.marie.framework.tracking.tracker.definition.TrackerDefinition.daily(
                    dev.maire.nourished.api.NourishedAPI.CALORIES_TRACKER_ID,
                    c.enableCalorieHistory() ? c.calorieHistoryRetentionDays() : 1));
        }
    }

    /**
     * Reconciles the calorie tracker's registration with the current config, so toggling
     * {@code enableCalorieTracking}/{@code enableCalorieHistory} from the config screen takes effect without a {@code /reload}.
     * Called from {@link NourishedConfig#syncModuleCache()}. MarieLib's registration window is
     * normally closed outside mod init/reload, so this briefly reopens it for the call.
     */
    public static void ensureCalorieTrackerRegistered() {
        if (MarieAPIState.isRegistrationAllowed()) {
            registerCalorieTracker();
            IntakeHistory.registerAll();
            return;
        }
        // TrackerRegistry is frozen outside mod init/reload, same as the API phase — reopening the phase alone isn't enough.
        boolean wasFrozen = TrackerRegistry.isFrozen();
        if (wasFrozen) {
            TrackerRegistry.unfreezeInternal();
        }
        try (var scope = MarieAPIState.openForDatapackReload()) {
            registerCalorieTracker();
            // intake trackers follow the same history toggle
            IntakeHistory.registerAll();
        } finally {
            if (wasFrozen) {
                TrackerRegistry.freezeInternal();
            }
        }
    }

    /**
     * Registers this mod's {@link ColorDefinition}s with MarieLib's color system: one per nutrient
     * (namespaced {@code nutrient.<key>}), one per activity module (via {@link
     * ActivityDrivenNutrientRegistry#registerColors()}), and one per HUD panel that composes its
     * background from a resolved color plus its own opacity config value.
     */
    private static void registerColorDefinitions() {
        for (NutrientRegistry.NutrientDef def : NutrientRegistry.getAll()) {
            MarieColors.registerColor(ColorDefinition.of(
                    ColorKey.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "nutrient." + def.key())),
                    def.color()));
            MarieColors.registerColor(ColorDefinition.of(
                    ColorKey.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "tooltip." + def.key())),
                    def.tooltipColor()));
        }
        ActivityDrivenNutrientRegistry.registerColors();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            registerClientPanelColorDefinitions();
        }
    }

    /** Client-only color keys, kept out of {@link #registerColorDefinitions()} so a dedicated server never loads client classes. */
    private static void registerClientPanelColorDefinitions() {
        dev.maire.nourished.client.colors.NourishedColors.register();
        dev.maire.nourished.client.colors.NourishedColors.registerIntakeBarColors();
    }

    /**
     * One-time migration of nutrient color overrides from their old {@link ColorRegistry} key (the
     * raw nutrient key, e.g. {@code "protein"}) to the new namespaced {@link ColorKey} string (e.g.
     * {@code "nourished:nutrient.protein"}) that {@code ColorHexRowWidget}/{@code MarieAPI.resolveColor}
     * now read/write. Safe to call on every load: skips any nutrient whose new key already has an
     * override, and removes the legacy entry after copying it so this only ever migrates a given
     * key once, letting a player's reset of the new key stick on subsequent launches.
     */
    private static void migrateNutrientColorKeys() {
        boolean migratedAny = false;
        for (String key : NutrientRegistry.getKeys()) {
            String newKey = ColorKey.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MODID, "nutrient." + key))
                    .id().toString();
            if (ColorRegistry.getArgb(newKey).isPresent()) {
                continue;
            }
            java.util.Optional<Integer> legacy = ColorRegistry.getArgb(key);
            if (legacy.isEmpty()) {
                continue;
            }
            ColorRegistry.setArgb(newKey, legacy.get());
            ColorRegistry.remove(key);
            migratedAny = true;
            LOGGER.info("[Nourished] Migrated custom nutrient color '{}' ({}) to new key '{}'",
                    key, String.format("0x%08X", legacy.get()), newKey);
        }
        if (migratedAny) {
            ColorRegistry.save();
        }
    }
}
