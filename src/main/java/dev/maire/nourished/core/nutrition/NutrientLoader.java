package dev.maire.nourished.core.nutrition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.maire.nourished.config.NourishedConfigPaths;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.core.nutrition.NutrientRegistry.NutrientDef;
import dev.marie.framework.api.value.ValueDefinition;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static dev.maire.nourished.core.nutrition.NutrientDefaults.DEFAULT_COLOR;
import static dev.maire.nourished.core.nutrition.NutrientDefaults.DEFAULT_CRITICAL_THRESHOLD;
import static dev.maire.nourished.core.nutrition.NutrientDefaults.DEFAULT_DECAY_RATE;
import static dev.maire.nourished.core.nutrition.NutrientDefaults.DEFAULT_EXCESS_THRESHOLD;
import static dev.maire.nourished.core.nutrition.NutrientDefaults.DEFAULT_LOW_THRESHOLD;
import static dev.maire.nourished.core.nutrition.NutrientRegistry.EXTERNALLY_REGISTERED;
import static dev.maire.nourished.core.nutrition.NutrientRegistry.INSTANCE;

/** Populates {@link NutrientRegistry} from config, datapacks, bundled defaults and external registrations. */
final class NutrientLoader {

    private NutrientLoader() {
    }

    static void doLoadDefinitions() {
        Path file = NourishedConfigPaths.nutrients();

        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                if (NutrientConfigIO.writeDefaultsIfPossible(file)) {
                    Nourished.LOGGER.info("[NutrientRegistry] Wrote default nutrients.json");
                }
            }
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    JsonArray arr = NutrientConfigIO.GSON.fromJson(r, JsonArray.class);
                    NutrientConfigIO.ensureValidConfigFile(file, arr);
                }
            }
            boolean usedBundledFallback = parse(file);
            FoodNutritionRegistry.clearTagKeyCache();
            if (usedBundledFallback) {
                NutrientConfigIO.repairConfigFile(file);
            }
            Nourished.LOGGER.info("[NutrientRegistry] Loaded {} nutrients from {}", INSTANCE.size(), file);
        } catch (IOException e) {
            Nourished.LOGGER.error("[NutrientRegistry] Failed to load nutrients.json, using built-in defaults", e);
            NourishedDiagnostics.configFile("NutrientRegistry", "nutrients.json", "load", e);
            loadDefaults();
            NutrientConfigIO.repairConfigFile(file);
        }
    }

    static void registerExternal(ValueDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        String key = Objects.requireNonNull(definition.getId(), "definition id");
        if (INSTANCE.contains(key)) {
            throw new IllegalArgumentException("Nutrient already registered: " + key);
        }
        if (!INSTANCE.isFrozen()) {
            NutrientDef def = NutrientDef.fromDefinition(definition);
            INSTANCE.register(key, def);
            EXTERNALLY_REGISTERED.put(key, def);
            NutrientValueSync.syncValueRegistryEntry(definition);
            Nourished.LOGGER.info("[NutrientRegistry] Registered external nutrient: {}", key);
            return;
        }
        INSTANCE.runWrite(() -> {
            List<NutrientDef> prior = new ArrayList<>(INSTANCE.valuesUnlocked());
            INSTANCE.resetUnlocked();
            for (NutrientDef d : prior) {
                INSTANCE.registerUnlocked(d.key(), d);
            }
            INSTANCE.registerUnlocked(key, NutrientDef.fromDefinition(definition));
            INSTANCE.freezeUnlocked();
        });
        EXTERNALLY_REGISTERED.put(key, NutrientDef.fromDefinition(definition));
        NutrientValueSync.syncValueRegistryEntry(definition);
        Nourished.LOGGER.info("[NutrientRegistry] Registered external nutrient: {}", key);
    }

    private static boolean parse(Path file) throws IOException {
        JsonArray arr = null;
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                arr = NutrientConfigIO.GSON.fromJson(r, JsonArray.class);
            }
        }
        final JsonArray configArray = arr;
        boolean[] usedBundledFallback = {false};
        boolean[] legacyBuiltinColorsRepaired = {false};
        INSTANCE.runWrite(() -> {
            INSTANCE.resetUnlocked();
            if (configArray == null) {
                Nourished.LOGGER.warn("[NutrientRegistry] nutrients.json was empty, using built-in defaults");
                usedBundledFallback[0] = true;
                loadDefaultsUnlocked();
                return;
            }
            int limit = 2000;
            if (configArray.size() > limit) {
                Nourished.LOGGER.warn("[NutrientRegistry] nutrients.json has {} entries, exceeding {} — truncating", configArray.size(), limit);
            }
            for (int i = 0; i < Math.min(configArray.size(), limit); i++) {
                JsonElement el = configArray.get(i);
                JsonObject obj = el.getAsJsonObject();
                JsonElement keyEl = obj.get("key");
                if (keyEl == null || !keyEl.isJsonPrimitive() || !keyEl.getAsJsonPrimitive().isString()) {
                    Nourished.LOGGER.warn("[NutrientRegistry] Skipping entry at index {} missing or invalid 'key'", i);
                    continue;
                }
                String key = keyEl.getAsString();
                String icon = obj.has("icon") ? obj.get("icon").getAsString() : NutrientDefaults.fallbackIconForKey(key);
                String displayName = obj.has("display_name") ? obj.get("display_name").getAsString() : key;
                int color = obj.has("color") ? obj.get("color").getAsInt() : DEFAULT_COLOR;
                int repairedColor = NutrientDefaults.repairLegacyBuiltinColor(key, color);
                if (repairedColor != color) {
                    legacyBuiltinColorsRepaired[0] = true;
                    color = repairedColor;
                }
                int tooltipColor = obj.has("tooltip_color") ? obj.get("tooltip_color").getAsInt() : DEFAULT_COLOR;
                float defaultDecayRate = obj.has("default_decay_rate") ? obj.get("default_decay_rate").getAsFloat() : DEFAULT_DECAY_RATE;
                float criticalThreshold = obj.has("critical_threshold") ? obj.get("critical_threshold").getAsFloat() : DEFAULT_CRITICAL_THRESHOLD;
                float lowThreshold = obj.has("low_threshold") ? obj.get("low_threshold").getAsFloat() : DEFAULT_LOW_THRESHOLD;
                float excessThreshold = obj.has("excess_threshold") ? obj.get("excess_threshold").getAsFloat() : DEFAULT_EXCESS_THRESHOLD;
                boolean beneficial = !obj.has("beneficial") || obj.get("beneficial").getAsBoolean();
                List<String> tags = new ArrayList<>();
                if (obj.has("tags")) {
                    for (JsonElement t : obj.getAsJsonArray("tags")) {
                        tags.add(t.getAsString());
                    }
                }
                INSTANCE.registerUnlocked(key, new NutrientDef(
                        key,
                        displayName,
                        color,
                        tooltipColor,
                        defaultDecayRate,
                        criticalThreshold,
                        lowThreshold,
                        excessThreshold,
                        icon,
                        Collections.unmodifiableList(tags),
                        beneficial
                ));
            }
            if (INSTANCE.valuesUnlocked().isEmpty()) {
                Nourished.LOGGER.warn("[NutrientRegistry] nutrients.json was empty, using built-in defaults");
                usedBundledFallback[0] = true;
                loadDefaultsUnlocked();
            } else {
                reapplyExternallyRegisteredUnlocked();
                INSTANCE.freezeUnlocked();
            }
        });
        if (legacyBuiltinColorsRepaired[0]) {
            NutrientRegistry.save();
            Nourished.LOGGER.info(
                    "[NutrientRegistry] Repaired legacy white (0xFFFFFFFF) colors for built-in nutrients in nutrients.json");
        }
        return usedBundledFallback[0];
    }

    private static void loadDefaultsUnlocked() {
        INSTANCE.resetUnlocked();
        for (NutrientDef def : NutrientDefaults.loadBundledDefaults()) {
            INSTANCE.registerUnlocked(def.key(), def);
        }
        reapplyExternallyRegisteredUnlocked();
        INSTANCE.freezeUnlocked();
    }

    private static void reapplyExternallyRegisteredUnlocked() {
        for (Map.Entry<String, NutrientDef> entry : EXTERNALLY_REGISTERED.entrySet()) {
            if (!INSTANCE.keysUnlocked().contains(entry.getKey())) {
                INSTANCE.registerUnlocked(entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * Re-applies EXTERNALLY_REGISTERED (KubeJS) entries if a prior reload dropped
     * any of them — same fallback safety net as NutrientCurveRegistry.reapplyExternals().
     */
    static void reapplyExternals() {
        if (EXTERNALLY_REGISTERED.isEmpty()) {
            return;
        }
        boolean anyMissing = false;
        for (Map.Entry<String, NutrientDef> entry : EXTERNALLY_REGISTERED.entrySet()) {
            NutrientDef current = INSTANCE.get(entry.getKey());
            if (current == null || !current.equals(entry.getValue())) {
                anyMissing = true;
                break;
            }
        }
        if (!anyMissing) {
            return;
        }
        INSTANCE.runWrite(() -> {
            List<NutrientDef> prior = new ArrayList<>(INSTANCE.valuesUnlocked());
            INSTANCE.resetUnlocked();
            for (NutrientDef d : prior) {
                INSTANCE.registerUnlocked(d.key(), d);
            }
            reapplyExternallyRegisteredUnlocked();
            INSTANCE.freezeUnlocked();
        });
        NutrientValueSync.syncToValueRegistry();
    }

    static void parseFromReader(Reader reader) {
        JsonArray arr = NutrientConfigIO.GSON.fromJson(reader, JsonArray.class);
        INSTANCE.runWrite(() -> {
            INSTANCE.resetUnlocked();
            if (arr == null || arr.isEmpty()) {
                Nourished.LOGGER.warn("[NutrientRegistry] Datapack nutrients.json was empty, using preset defaults");
                loadDefaultsUnlocked();
                return;
            }
            for (int i = 0; i < arr.size(); i++) {
                registerNutrientRow(arr.get(i).getAsJsonObject(), i);
            }
            if (INSTANCE.valuesUnlocked().isEmpty()) {
                Nourished.LOGGER.warn("[NutrientRegistry] Datapack nutrients.json had no valid entries, using preset defaults");
                loadDefaultsUnlocked();
                return;
            }
            reapplyExternallyRegisteredUnlocked();
            INSTANCE.freezeUnlocked();
        });
        FoodNutritionRegistry.clearTagKeyCache();
    }

    private static void registerNutrientRow(JsonObject obj, int index) {
        JsonElement keyEl = obj.get("key");
        if (keyEl == null || !keyEl.isJsonPrimitive() || !keyEl.getAsJsonPrimitive().isString()) {
            Nourished.LOGGER.warn("[NutrientRegistry] Skipping datapack entry at index {} missing or invalid 'key'", index);
            return;
        }
        String key = keyEl.getAsString();
        String icon = obj.has("icon") ? obj.get("icon").getAsString() : NutrientDefaults.fallbackIconForKey(key);
        String displayName = obj.has("display_name") ? obj.get("display_name").getAsString() : key;
        int color = obj.has("color") ? obj.get("color").getAsInt() : DEFAULT_COLOR;
        int tooltipColor = obj.has("tooltip_color") ? obj.get("tooltip_color").getAsInt() : DEFAULT_COLOR;
        float defaultDecayRate = obj.has("default_decay_rate") ? obj.get("default_decay_rate").getAsFloat() : DEFAULT_DECAY_RATE;
        float criticalThreshold = obj.has("critical_threshold") ? obj.get("critical_threshold").getAsFloat() : DEFAULT_CRITICAL_THRESHOLD;
        float lowThreshold = obj.has("low_threshold") ? obj.get("low_threshold").getAsFloat() : DEFAULT_LOW_THRESHOLD;
        float excessThreshold = obj.has("excess_threshold") ? obj.get("excess_threshold").getAsFloat() : DEFAULT_EXCESS_THRESHOLD;
        boolean beneficial = !obj.has("beneficial") || obj.get("beneficial").getAsBoolean();
        List<String> tags = new ArrayList<>();
        if (obj.has("tags")) {
            for (JsonElement t : obj.getAsJsonArray("tags")) {
                tags.add(t.getAsString());
            }
        }
        INSTANCE.registerUnlocked(key, new NutrientDef(
                key,
                displayName,
                color,
                tooltipColor,
                defaultDecayRate,
                criticalThreshold,
                lowThreshold,
                excessThreshold,
                icon,
                Collections.unmodifiableList(tags),
                beneficial
        ));
    }

    static void loadDefaults() {
        INSTANCE.runWrite(NutrientLoader::loadDefaultsUnlocked);
    }
}
