package dev.maire.nourished.modules.RawFood.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.maire.nourished.config.NourishedConfigPaths;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.modules.RawFood.rawInfo.RawFoodResistanceConfig;
import dev.marie.framework.util.MarieValidation;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;

// Writes raw_food.json (bundled defaults or current state) and the readme.
final class RawFoodConfigWriter {

    private RawFoodConfigWriter() {}

    static void writeReadmeIfAbsent(Path readmeDir) throws IOException {
        Path readme = readmeDir.resolve("RAW_FOOD_README.md");
        if (Files.exists(readme)) {
            return;
        }
        String resourcePath = "/data/" + Nourished.MODID + "/config/RAW_FOOD_README.md";
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream(resourcePath.substring(1))) {
            if (in == null) {
                Nourished.LOGGER.warn("[RawFoodConfig] No bundled RAW_FOOD_README.md, skipping write");
                return;
            }
            Files.copy(in, readme);
        }
    }

    static void writeDefaults(Path file) throws IOException {
        try (InputStream in = RawFoodConfig.class.getResourceAsStream(RawFoodConfig.DEFAULT_RESOURCE_PATH)) {
            if (in == null) {
                throw new IOException("Missing bundled " + RawFoodConfig.DEFAULT_RESOURCE_PATH);
            }
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void writeCurrent(Path file) throws IOException {
        JsonObject root = new JsonObject();
        root.addProperty("memory_secs", RawFoodConfig.memorySecs);
        root.add("tokens", tokensToJson());
        root.add("tiers", tiersToJson());
        root.add("gut", gutToJson());
        MarieValidation.assertPathUnder(file, NourishedConfigPaths.root(), "RawFoodConfig");
        try (Writer writer = Files.newBufferedWriter(file)) {
            RawFoodConfig.GSON.toJson(root, writer);
        }
    }

    private static JsonObject tokensToJson() {
        JsonObject tokens = new JsonObject();
        for (RawSeverity severity : RawSeverity.values()) {
            if (severity == RawSeverity.FINE) {
                continue;
            }
            JsonArray arr = new JsonArray();
            for (Map.Entry<String, RawSeverity> entry : RawFoodConfig.TOKEN_MAP.entrySet()) {
                if (entry.getValue() == severity) {
                    arr.add(entry.getKey());
                }
            }
            tokens.add(severity.name().toLowerCase(Locale.ROOT), arr);
        }
        return tokens;
    }

    private static JsonObject tiersToJson() {
        JsonObject tiers = new JsonObject();
        for (RawSeverity severity : RawSeverity.values()) {
            RawFoodTierDef tier = RawFoodConfig.getTier(severity);
            JsonObject obj = new JsonObject();
            JsonArray effectPool = new JsonArray();
            for (String effect : tier.effectPool()) {
                effectPool.add(effect);
            }
            obj.add("effect_pool", effectPool);
            obj.addProperty("duration_ticks", tier.durationTicks());
            obj.addProperty("amplifier", tier.amplifier());
            obj.addProperty("nutrient_penalty", tier.nutrientPenalty());
            obj.addProperty("missed_opportunity_multiplier", tier.missedOpportunityMultiplier());

            RawFoodResistanceConfig resistance = RawFoodConfig.RESISTANCE_CONFIGS.get(severity);
            if (resistance != null) {
                obj.add("resistance", resistanceToJson(resistance));
            }
            tiers.add(severity.name().toLowerCase(Locale.ROOT), obj);
        }
        return tiers;
    }

    private static JsonObject resistanceToJson(RawFoodResistanceConfig resistance) {
        JsonObject obj = new JsonObject();
        obj.addProperty("threshold", resistance.resistanceThreshold());
        obj.addProperty("max_resistance", resistance.maxResistance());
        JsonObject weights = new JsonObject();
        for (Map.Entry<String, Float> entry : resistance.nutrientWeights().entrySet()) {
            weights.addProperty(entry.getKey(), entry.getValue());
        }
        obj.add("nutrient_weights", weights);
        return obj;
    }

    private static JsonObject gutToJson() {
        JsonObject gut = new JsonObject();
        gut.addProperty("tick_interval", RawFoodConfig.gutTickInterval);
        gut.addProperty("base_recovery_rate", RawFoodConfig.baseRecoveryRate);
        gut.addProperty("cooked_food_recovery_rate", RawFoodConfig.cookedFoodRecoveryRate);
        gut.addProperty("diversity_threshold", RawFoodConfig.diversityThreshold);
        gut.addProperty("diversity_bonus_rate", RawFoodConfig.diversityBonusRate);
        gut.addProperty("sensitivity_decay_rate", RawFoodConfig.sensitivityDecayRate);
        gut.addProperty("max_sensitivity_multiplier", RawFoodConfig.maxSensitivityMultiplier);
        gut.addProperty("sensitivity_increment_per_raw_eat", RawFoodConfig.sensitivityIncrementPerRawEat);
        return gut;
    }
}
