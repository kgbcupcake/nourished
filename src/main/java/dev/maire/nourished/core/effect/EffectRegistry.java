package dev.maire.nourished.core.effect;

import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.config.NourishedConfigPaths;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.marie.framework.api.ApiStatus;
import dev.maire.nourished.core.Nourished;
import dev.marie.framework.registry.ListRegistry;
import dev.marie.framework.data.DatapackSchema;
import dev.marie.framework.util.MarieJsonUtils;
import dev.marie.framework.util.MarieResourceLoader;
import dev.marie.framework.util.MarieValidation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads effect definitions from config/nourished/gameplay/effects.json.
 * Writes a default file on first run. Call {@link #load()} after
 * {@link dev.maire.nourished.core.nutrition.NutrientRegistry#load()}.
 */
@ApiStatus.Internal
public class EffectRegistry {

    public record EffectDef(
            String id,
            String effect,
            String nutrient,
            String trigger,
            double threshold,
            int amplifier,
            int durationTicks,
            boolean enabled,
            double thresholdMax,
            boolean ambient,
            boolean showParticles
    ) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final ListRegistry<EffectDef> INSTANCE =
            new ListRegistry<>("EffectRegistry", null);
    private static final Set<String> previousEffectIds = new HashSet<>();

    private static final String[] DEFAULT_EFFECT_RESOURCES = {
            "protein_penalty",
            "carbs_penalty",
            "vitamins_penalty",
            "hydration_penalty",
            "all_high_health",
            "all_high_regen"
    };

    public static List<EffectDef> getAll() {
        return INSTANCE.values();
    }

    /**
     * Registers an externally-defined effect via the public API.
     * Called by {@link dev.maire.nourished.api.NourishedAPI#registerCustomEffect}.
     */
    public static void registerExternal(dev.marie.framework.api.effects.ThresholdEffect definition) {
        String trigger = switch (definition.getThresholdType()) {
            case CRITICAL -> "below";
            case LOW -> "below";
            case EXCESS -> "above";
            case BONUS -> "all_above";
        };
        String incomingNutrient = definition.getValueKey();
        String incomingEffect = definition.getEffectId().toString();
        List<EffectDef> next = new ArrayList<>();
        for (EffectDef d : INSTANCE.values()) {
            if (d.nutrient().equals(incomingNutrient) && d.trigger().equals(trigger)
                    && d.effect().equals(incomingEffect)) {
                continue;
            }
            next.add(d);
        }
        EffectDef def = new EffectDef(
                "api_" + definition.getValueKey() + "_" + definition.getEffectId().getPath(),
                incomingEffect,
                incomingNutrient,
                trigger,
                definition.getThreshold(),
                definition.getAmplifier(),
                definition.getDuration(),
                true,
                1.0,
                true,
                false
        );
        INSTANCE.runWrite(() -> {
            INSTANCE.resetUnlocked();
            for (EffectDef d : next) {
                INSTANCE.registerUnlocked(d);
            }
            INSTANCE.registerUnlocked(def);
            INSTANCE.freezeUnlocked();
        });
        Nourished.LOGGER.info("[EffectRegistry] Registered external effect (replaced existing if matched): {}", def.id());
    }

    public static void upsertFromDatapack(dev.marie.framework.api.effects.ThresholdEffect definition) {
        String trigger = switch (definition.getThresholdType()) {
            case CRITICAL, LOW -> "below";
            case EXCESS -> "above";
            case BONUS -> "all_above";
        };
        String effect = definition.getEffectId().toString();
        String nutrient = definition.getValueKey();
        double threshold = definition.getThreshold();

        List<EffectDef> current = new ArrayList<>(INSTANCE.values());
        int matchIndex = -1;
        for (int i = 0; i < current.size(); i++) {
            EffectDef d = current.get(i);
            if (d.nutrient().equals(nutrient) && d.trigger().equals(trigger)
                    && d.effect().equals(effect)) {
                matchIndex = i;
                break;
            }
        }

        EffectDef newDef;
        if (matchIndex >= 0) {
            EffectDef old = current.get(matchIndex);
            newDef = new EffectDef(old.id(), effect, nutrient, trigger, threshold,
                    definition.getAmplifier(), definition.getDuration(),
                    old.enabled(), old.thresholdMax(), old.ambient(), old.showParticles());
            current.set(matchIndex, newDef);
        } else {
            newDef = new EffectDef("api_" + nutrient + "_" + definition.getEffectId().getPath(),
                    effect, nutrient, trigger, threshold,
                    definition.getAmplifier(), definition.getDuration(),
                    true, 1.0, true, false);
            current.add(newDef);
        }

        try {
            saveAll(current);
        } catch (IOException e) {
            Nourished.LOGGER.warn("[EffectRegistry] Failed to persist datapack effect upsert: {}", e.getMessage());
        }
    }

    public static Set<String> getPreviousEffectIds() {
        return Collections.unmodifiableSet(previousEffectIds);
    }

    public static void load() {
        Path configDir = NourishedConfigPaths.root();
        Path file = NourishedConfigPaths.effects();

        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                writeDefaults(file);
                Nourished.LOGGER.info("[EffectRegistry] Wrote default effects.json");
            }
            parse(file);
            Nourished.LOGGER.info("[EffectRegistry] Loaded {} effects from {}", INSTANCE.size(), file);
        } catch (IOException e) {
            Nourished.LOGGER.error("[EffectRegistry] Failed to load effects.json, using built-in defaults", e);
            NourishedDiagnostics.configFile("EffectRegistry", "effects.json", "load", e);
            loadDefaults();
        }

        try {
            Path readmeDir = NourishedConfigPaths.readme();
            Files.createDirectories(readmeDir);
            writeReadmeIfAbsent(readmeDir);
        } catch (IOException e) {
            Nourished.LOGGER.warn("[EffectRegistry] Failed to write EFFECTS_README.md", e);
        }
    }

    private static void writeReadmeIfAbsent(Path readmeDir) throws IOException {
        Path readme = readmeDir.resolve("EFFECTS_README.md");
        if (Files.exists(readme)) {
            return;
        }
        String resourcePath = "/data/" + Nourished.MODID + "/config/EFFECTS_README.md";
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream(resourcePath.substring(1))) {
            if (in == null) {
                Nourished.LOGGER.warn("[EffectRegistry] No bundled EFFECTS_README.md, skipping write");
                return;
            }
            Files.copy(in, readme);
        }
    }

    public static void reload() {
        Nourished.LOGGER.info("[EffectRegistry] Reloading effects.json");
        load();
        EffectConflictDetector.clearWarned();
        NutritionEffectApplier.clearWarnedPlayers();
    }

    /**
     * Saves the current registry state back to config/nourished/gameplay/effects.json.
     * Uses the same object-array shape expected by the config file.
     */
    public static void save() {
        Path configDir = NourishedConfigPaths.root();
        Path file = NourishedConfigPaths.effects();
        try {
            Files.createDirectories(file.getParent());
            JsonArray arr = new JsonArray();
            for (EffectDef def : INSTANCE.values()) {
                JsonObject obj = new JsonObject();
                obj.addProperty("id", def.id());
                obj.addProperty("effect", def.effect());
                obj.addProperty("nutrient", def.nutrient());
                obj.addProperty("trigger", def.trigger());
                obj.addProperty("threshold", def.threshold());
                obj.addProperty("amplifier", def.amplifier());
                obj.addProperty("duration_ticks", def.durationTicks());
                obj.addProperty("enabled", def.enabled());
                obj.addProperty("threshold_max", def.thresholdMax());
                obj.addProperty("ambient", def.ambient());
                obj.addProperty("show_particles", def.showParticles());
                arr.add(obj);
            }
            MarieValidation.assertPathUnder(file, configDir, "EffectRegistry");
            try (Writer w = Files.newBufferedWriter(file)) {
                GSON.toJson(arr, w);
            }
            Nourished.LOGGER.info("[EffectRegistry] Saved {} effects to {}", arr.size(), file);
        } catch (IOException e) {
            Nourished.LOGGER.error("[EffectRegistry] Failed to save effects.json", e);
            NourishedDiagnostics.configFile("EffectRegistry", "effects.json", "save", e);
        }
    }

    /**
     * Attempts to load from datapack first, then falls back to config folder.
     * Call this from a reload listener when datapacks are available.
     */
    public static void loadFromDatapack(ResourceManager resourceManager) {
        MarieResourceLoader.loadFromModConfig(
                resourceManager,
                "config/effects.json",
                EffectRegistry::parseFromReader,
                EffectRegistry::load,
                "[EffectRegistry] Loaded from datapack override",
                "[EffectRegistry] Failed to load from datapack, falling back to config folder",
                "[EffectRegistry] Loaded from config folder"
        );
    }

    private static void parseJson(JsonArray arr) {
        int limit = 2000;
        if (arr.size() > limit) {
            Nourished.LOGGER.warn("[EffectRegistry] effects.json has {} entries, exceeding {} — truncating", arr.size(), limit);
        }
        for (int i = 0; i < Math.min(arr.size(), limit); i++) {
            JsonElement el = arr.get(i);
            JsonObject obj = el.getAsJsonObject();
            com.google.gson.JsonElement idEl = obj.get("id");
            if (idEl == null || !idEl.isJsonPrimitive() || !idEl.getAsJsonPrimitive().isString()) {
                Nourished.LOGGER.warn("[EffectRegistry] Skipping entry at index {} missing or invalid 'id'", i);
                continue;
            }
            com.google.gson.JsonElement effectEl = obj.get("effect");
            if (effectEl == null || !effectEl.isJsonPrimitive() || !effectEl.getAsJsonPrimitive().isString()) {
                Nourished.LOGGER.warn("[EffectRegistry] Skipping entry at index {} missing or invalid 'effect'", i);
                continue;
            }
            String id = idEl.getAsString();
            String effect = effectEl.getAsString();
            String nutrient = obj.get("nutrient").getAsString();
            String trigger = obj.get("trigger").getAsString();
            if (!obj.has("threshold") || !obj.has("amplifier") || !obj.has("duration_ticks")) {
                Nourished.LOGGER.warn("[EffectRegistry] Skipping effect '{}' missing required numeric fields", id);
                continue;
            }
            double threshold = obj.get("threshold").getAsDouble();
            int amplifier = obj.get("amplifier").getAsInt();
            int durationTicks = obj.get("duration_ticks").getAsInt();
            boolean enabled = MarieJsonUtils.getOptionalBoolean(obj, "enabled", true);
            double thresholdMax = MarieJsonUtils.getOptionalDouble(obj, "threshold_max", 1.0);
            boolean ambient = MarieJsonUtils.getOptionalBoolean(obj, "ambient", true);
            boolean showParticles = MarieJsonUtils.getOptionalBoolean(obj, "show_particles", false);
            INSTANCE.registerUnlocked(new EffectDef(id, effect, nutrient, trigger, threshold, amplifier, durationTicks, enabled, thresholdMax, ambient, showParticles));
        }
    }

    private static void parseFromReader(Reader reader) {
        JsonArray arr = GSON.fromJson(reader, JsonArray.class);
        if (arr == null || arr.isEmpty()) {
            Nourished.LOGGER.warn("[EffectRegistry] Data was empty, using built-in defaults");
            loadDefaults();
            return;
        }
        INSTANCE.runWrite(() -> {
            snapshotPreviousEffectIdsAndResetUnlocked();
            parseJson(arr);
            if (INSTANCE.valuesUnlocked().isEmpty()) {
                for (EffectDef def : loadBundledDefaults()) {
                    INSTANCE.registerUnlocked(def);
                }
            }
            INSTANCE.freezeUnlocked();
        });
    }

    private static void parse(Path file) throws IOException {
        JsonArray arr;
        try (Reader r = Files.newBufferedReader(file)) {
            arr = GSON.fromJson(r, JsonArray.class);
        }
        INSTANCE.runWrite(() -> {
            snapshotPreviousEffectIdsAndResetUnlocked();
            if (arr != null) {
                parseJson(arr);
            }
            if (INSTANCE.valuesUnlocked().isEmpty()) {
                Nourished.LOGGER.warn("[EffectRegistry] effects.json was empty, using built-in defaults");
                for (EffectDef def : loadBundledDefaults()) {
                    INSTANCE.registerUnlocked(def);
                }
            }
            INSTANCE.freezeUnlocked();
        });
    }

    private static void snapshotPreviousEffectIdsAndResetUnlocked() {
        List<EffectDef> old = INSTANCE.valuesUnlocked();
        previousEffectIds.clear();
        for (EffectDef def : old) {
            previousEffectIds.add(def.effect());
        }
        INSTANCE.resetUnlocked();
    }

    private static void loadDefaults() {
        INSTANCE.runWrite(() -> {
            snapshotPreviousEffectIdsAndResetUnlocked();
            for (EffectDef def : loadBundledDefaults()) {
                INSTANCE.registerUnlocked(def);
            }
            INSTANCE.freezeUnlocked();
        });
    }

    private static void writeDefaults(Path file) throws IOException {
        writeDefinitionsToPath(file, loadBundledDefaults());
    }

    /**
     * Writes the given definitions to {@code config/nourished/gameplay/effects.json} and replaces the in-memory registry.
     */
    public static void saveAll(List<EffectDef> definitions) throws IOException {
        Path configDir = NourishedConfigPaths.root();
        Path file = NourishedConfigPaths.effects();
        Files.createDirectories(file.getParent());
        writeDefinitionsToPath(file, definitions);
        INSTANCE.runWrite(() -> {
            INSTANCE.resetUnlocked();
            for (EffectDef def : definitions) {
                INSTANCE.registerUnlocked(def);
            }
            INSTANCE.freezeUnlocked();
        });
    }

    private static void writeDefinitionsToPath(Path file, List<EffectDef> definitions) throws IOException {
        JsonArray arr = new JsonArray();
        for (EffectDef def : definitions) {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", def.id());
            obj.addProperty("effect", def.effect());
            obj.addProperty("nutrient", def.nutrient());
            obj.addProperty("trigger", def.trigger());
            obj.addProperty("threshold", def.threshold());
            obj.addProperty("amplifier", def.amplifier());
            obj.addProperty("duration_ticks", def.durationTicks());
            obj.addProperty("enabled", def.enabled());
            obj.addProperty("threshold_max", def.thresholdMax());
            obj.addProperty("ambient", def.ambient());
            obj.addProperty("show_particles", def.showParticles());
            arr.add(obj);
        }
        MarieValidation.assertPathUnder(file, NourishedConfigPaths.root(), "EffectRegistry");
        try (Writer w = Files.newBufferedWriter(file)) {
            GSON.toJson(arr, w);
        }
    }

    private static List<EffectDef> loadBundledDefaults() {
        List<EffectDef> defaults = new ArrayList<>();
        for (String stem : DEFAULT_EFFECT_RESOURCES) {
            String resourcePath = "/data/" + Nourished.MODID + "/" + DatapackSchema.root() + "/effects/" + stem + ".json";
            try (InputStream in = EffectRegistry.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    continue;
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    JsonObject obj = GSON.fromJson(reader, JsonObject.class);
                    if (obj == null) {
                        continue;
                    }
                    String nutrient = obj.has(DatapackSchema.KEY_VALUE_KEY)
                            ? obj.get(DatapackSchema.KEY_VALUE_KEY).getAsString()
                            : "all";
                    String thresholdType = obj.has("threshold_type") ? obj.get("threshold_type").getAsString() : "LOW";
                    String trigger = switch (thresholdType.toUpperCase(java.util.Locale.ROOT)) {
                        case "EXCESS" -> "above";
                        case "BONUS" -> "all_above";
                        default -> "below";
                    };
                    defaults.add(new EffectDef(
                            stem,
                            obj.get("effect_id").getAsString(),
                            nutrient,
                            trigger,
                            obj.has("threshold") ? obj.get("threshold").getAsDouble() : 0.25,
                            obj.has("amplifier") ? obj.get("amplifier").getAsInt() : 0,
                            obj.has("duration") ? obj.get("duration").getAsInt() : 140,
                            true,
                            1.0,
                            true,
                            false
                    ));
                }
            } catch (IOException e) {
                Nourished.LOGGER.warn("[EffectRegistry] Failed to load bundled effect {}: {}", stem, e.getMessage());
            }
        }
        return defaults;
    }
}
