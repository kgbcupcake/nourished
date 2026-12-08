package dev.maire.nourished.modules.RawFood.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.nutrition.NutrientRegistry;
import dev.maire.nourished.modules.RawFood.rawInfo.CookednessResolver;
import dev.maire.nourished.modules.RawFood.rawInfo.RawFoodResistanceConfig;
import dev.marie.framework.util.MarieJsonUtils;
import net.minecraft.resources.ResourceLocation;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Reads raw_food.json layers into RawFoodConfig's static state.
final class RawFoodConfigParser {

    private RawFoodConfigParser() {}

    static void parseFromReader(Reader reader) {
        JsonObject root = RawFoodConfig.GSON.fromJson(reader, JsonObject.class);
        if (root == null) {
            Nourished.LOGGER.warn("[RawFoodConfig] raw_food.json was empty, keeping lower-priority values");
            return;
        }
        if (root.has("memory_secs")) {
            RawFoodConfig.memorySecs = Math.max(0, root.get("memory_secs").getAsInt());
        }
        if (root.has("tokens") && root.get("tokens").isJsonObject()) {
            parseTokens(root.getAsJsonObject("tokens"));
        }
        if (root.has("overrides") && root.get("overrides").isJsonObject()) {
            parseOverrides(root.getAsJsonObject("overrides"));
        }
        if (root.has("tiers") && root.get("tiers").isJsonObject()) {
            parseTiers(root.getAsJsonObject("tiers"));
        }
        if (root.has("gut") && root.get("gut").isJsonObject()) {
            parseGut(root.getAsJsonObject("gut"));
        }
    }

    private static void parseGut(JsonObject gut) {
        RawFoodConfig.gutTickInterval = MarieJsonUtils.getOptionalInt(gut, "tick_interval", RawFoodConfig.gutTickInterval);
        RawFoodConfig.baseRecoveryRate = MarieJsonUtils.getOptionalFloat(gut, "base_recovery_rate", RawFoodConfig.baseRecoveryRate);
        RawFoodConfig.cookedFoodRecoveryRate = MarieJsonUtils.getOptionalFloat(gut, "cooked_food_recovery_rate", RawFoodConfig.cookedFoodRecoveryRate);
        RawFoodConfig.diversityThreshold = MarieJsonUtils.getOptionalFloat(gut, "diversity_threshold", RawFoodConfig.diversityThreshold);
        RawFoodConfig.diversityBonusRate = MarieJsonUtils.getOptionalFloat(gut, "diversity_bonus_rate", RawFoodConfig.diversityBonusRate);
        RawFoodConfig.sensitivityDecayRate = MarieJsonUtils.getOptionalFloat(gut, "sensitivity_decay_rate", RawFoodConfig.sensitivityDecayRate);
        RawFoodConfig.maxSensitivityMultiplier = MarieJsonUtils.getOptionalFloat(gut, "max_sensitivity_multiplier", RawFoodConfig.maxSensitivityMultiplier);
        RawFoodConfig.sensitivityIncrementPerRawEat = MarieJsonUtils.getOptionalFloat(gut, "sensitivity_increment_per_raw_eat", RawFoodConfig.sensitivityIncrementPerRawEat);
    }

    private static void parseOverrides(JsonObject overrides) {
        for (Map.Entry<String, JsonElement> entry : overrides.entrySet()) {
            try {
                ResourceLocation itemId = ResourceLocation.parse(entry.getKey());
                float cookedness = entry.getValue().getAsFloat();
                CookednessResolver.registerOverride(itemId, cookedness);
            } catch (RuntimeException e) {
                Nourished.LOGGER.warn("[RawFoodConfig] Ignoring invalid cookedness override '{}'", entry.getKey());
            }
        }
    }

    private static void parseTokens(JsonObject tokens) {
        for (Map.Entry<String, JsonElement> entry : tokens.entrySet()) {
            RawSeverity severity = parseSeverity(entry.getKey());
            if (severity == null || !entry.getValue().isJsonArray()) {
                continue;
            }
            JsonArray arr = entry.getValue().getAsJsonArray();
            for (JsonElement element : arr) {
                String token = element.getAsString().toLowerCase(Locale.ROOT);
                if (!token.isBlank()) {
                    RawFoodConfig.TOKEN_MAP.put(token, severity);
                }
            }
        }
    }

    private static void parseTiers(JsonObject tiers) {
        for (Map.Entry<String, JsonElement> entry : tiers.entrySet()) {
            RawSeverity severity = parseSeverity(entry.getKey());
            if (severity == null || !entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject obj = entry.getValue().getAsJsonObject();
            RawFoodTierDef previous = RawFoodConfig.getTier(severity);
            List<String> effectPool = obj.has("effect_pool") && obj.get("effect_pool").isJsonArray()
                    ? parseEffectPool(obj.getAsJsonArray("effect_pool"))
                    : previous.effectPool();
            int durationTicks = MarieJsonUtils.getOptionalInt(obj, "duration_ticks", previous.durationTicks());
            int amplifier = MarieJsonUtils.getOptionalInt(obj, "amplifier", previous.amplifier());
            float nutrientPenalty = MarieJsonUtils.getOptionalFloat(obj, "nutrient_penalty", previous.nutrientPenalty());
            float missedOpportunityMultiplier = MarieJsonUtils.getOptionalFloat(obj, "missed_opportunity_multiplier", previous.missedOpportunityMultiplier());
            RawFoodConfig.TIERS.put(severity, new RawFoodTierDef(effectPool, durationTicks, amplifier, nutrientPenalty, missedOpportunityMultiplier));

            if (obj.has("resistance") && obj.get("resistance").isJsonObject()) {
                RawFoodConfig.RESISTANCE_CONFIGS.put(severity, parseResistanceConfig(obj.getAsJsonObject("resistance")));
            }
        }
    }

    private static RawFoodResistanceConfig parseResistanceConfig(JsonObject resistance) {
        float threshold = MarieJsonUtils.getOptionalFloat(resistance, "threshold", 1.0f);
        float maxResistance = MarieJsonUtils.getOptionalFloat(resistance, "max_resistance", 0.0f);

        Map<String, Float> nutrientWeights = new LinkedHashMap<>();
        if (resistance.has("nutrient_weights") && resistance.get("nutrient_weights").isJsonObject()) {
            JsonObject weights = resistance.getAsJsonObject("nutrient_weights");
            List<String> validKeys = NutrientRegistry.getKeys();
            for (Map.Entry<String, JsonElement> entry : weights.entrySet()) {
                String valueKey = entry.getKey();
                if (!validKeys.contains(valueKey)) {
                    Nourished.LOGGER.warn("[RawFoodConfig] Unknown nutrient key '{}' in resistance config, skipping", valueKey);
                    continue;
                }
                float weight = entry.getValue().getAsFloat();
                nutrientWeights.put(valueKey, weight);
            }
        }

        return new RawFoodResistanceConfig(Map.copyOf(nutrientWeights), threshold, maxResistance);
    }

    private static List<String> parseEffectPool(JsonArray arr) {
        List<String> pool = new ArrayList<>();
        for (JsonElement element : arr) {
            String id = element.getAsString();
            if (!id.isBlank()) {
                pool.add(id);
            }
        }
        return List.copyOf(pool);
    }

    private static RawSeverity parseSeverity(String value) {
        try {
            return RawSeverity.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            Nourished.LOGGER.warn("[RawFoodConfig] Ignoring unknown raw food severity '{}'", value);
            return null;
        }
    }
}
