package dev.maire.nourished.core.nutrition;

import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.nutrition.NutrientRegistry.NutrientDef;
import dev.marie.framework.api.registry.ValueRegistry;
import dev.marie.framework.api.value.ValueDefinition;
import dev.marie.framework.config.FeatureFlagCache;
import dev.marie.framework.runtime.SourceRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Publishes nutrients into MarieLib's {@link ValueRegistry} and {@link SourceRegistry}. */
final class NutrientValueSync {

    private NutrientValueSync() {
    }

    static void syncToValueRegistry() {
        ValueRegistry.resetInternal();
        for (NutrientDef def : NutrientRegistry.getAll()) {
            ValueRegistry.register(def.toValueDefinition());
        }
        ValueRegistry.freezeInternal();
    }

    static void syncToValueRegistryUnfrozen() {
        for (NutrientDef def : NutrientRegistry.getAll()) {
            if (ValueRegistry.get(def.key()) == null) {
                ValueRegistry.register(def.toValueDefinition());
            }
        }
    }

    /**
     * Publishes a single external nutrient into {@link ValueRegistry} so it passes
     * requireValueKey checks immediately — including mid-script (before syncAndFreeze runs)
     * and mid-game (after the registry is already frozen).
     */
    static void syncValueRegistryEntry(ValueDefinition definition) {
        if (ValueRegistry.get(definition.getId()) != null) {
            return;
        }
        if (!ValueRegistry.isFrozen()) {
            ValueRegistry.register(definition);
            return;
        }
        List<ValueDefinition> prior = new ArrayList<>(ValueRegistry.getAll());
        ValueRegistry.resetInternal();
        for (ValueDefinition d : prior) {
            ValueRegistry.register(d);
        }
        ValueRegistry.register(definition);
        ValueRegistry.freezeInternal();
    }

    static void registerClassificationsFromTags() {
        if (FeatureFlagCache.enableDebugLogging()) {
            Nourished.LOGGER.debug("registerClassificationsFromTags starting");
        }
        int count = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            Map<String, Float> scores = FoodNutritionRegistry.getNutrientTagScores(item);
            if (scores.isEmpty()) {
                continue;
            }
            ResourceLocation itemId = item.builtInRegistryHolder().key().location();
            for (Map.Entry<String, Float> entry : scores.entrySet()) {
                SourceRegistry.registerClassification(itemId, entry.getKey(), entry.getValue());
                count++;
            }
        }
        if (FeatureFlagCache.enableDebugLogging()) {
            Nourished.LOGGER.debug("registerClassificationsFromTags complete — {} classifications registered", count);
        }
    }
}
