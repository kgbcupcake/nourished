package dev.maire.nourished.core.nutrition;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.maire.nourished.config.NourishedConfigPaths;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.core.nutrition.NutrientRegistry.NutrientDef;
import dev.marie.framework.config.FeatureFlagCache;
import dev.marie.framework.diagnostics.api.FailureCategory;
import dev.marie.framework.util.MarieValidation;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Disk IO for nutrients.json: validation, default writing, repair, save and the bundled README. */
final class NutrientConfigIO {

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> REQUIRED_FIELDS = Collections.unmodifiableSet(new LinkedHashSet<>(List.of(
            "key",
            "display_name",
            "color",
            "default_decay_rate",
            "critical_threshold",
            "low_threshold",
            "excess_threshold",
            "beneficial",
            "icon",
            "tags"
    )));

    private NutrientConfigIO() {
    }

    static void save() {
        Path file = NourishedConfigPaths.nutrients();
        try {
            Files.createDirectories(file.getParent());
            List<NutrientDef> toWrite = NutrientRegistry.INSTANCE.values().stream()
                    .filter(def -> !NutrientRegistry.EXTERNALLY_REGISTERED.containsKey(def.key()))
                    .toList();
            writeNutrientsToPath(file, toWrite);
            Nourished.LOGGER.info("[NutrientRegistry] Saved nutrients.json ({} entries)", toWrite.size());
        } catch (IOException e) {
            Nourished.LOGGER.error("[NutrientRegistry] Failed to save nutrients.json", e);
            NourishedDiagnostics.configFile("NutrientRegistry", "nutrients.json", "save", e);
        }
    }

    static void writeReadme() {
        try {
            Path readmeDir = NourishedConfigPaths.readme();
            Files.createDirectories(readmeDir);
            writeReadmeIfAbsent(readmeDir);
        } catch (IOException e) {
            Nourished.LOGGER.warn("[NutrientRegistry] Failed to write NUTRIENTS_README.md", e);
        }
    }

    private static void writeReadmeIfAbsent(Path readmeDir) throws IOException {
        Path readme = readmeDir.resolve("NUTRIENTS_README.md");
        if (Files.exists(readme)) {
            return;
        }
        String resourcePath = "/data/" + Nourished.MODID + "/config/NUTRIENTS_README.md";
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream(resourcePath.substring(1))) {
            if (in == null) {
                Nourished.LOGGER.warn("[NutrientRegistry] No bundled NUTRIENTS_README.md, skipping write");
                return;
            }
            Files.copy(in, readme);
        }
    }

    static void ensureValidConfigFile(Path file, JsonArray arr) throws IOException {
        if (!isInvalidConfig(arr)) {
            return;
        }
        if (arr == null) {
            Nourished.LOGGER.info("[NutrientRegistry] nutrients.json is missing or unreadable — regenerating");
        } else if (arr.isEmpty()) {
            Nourished.LOGGER.info("[NutrientRegistry] nutrients.json is empty — regenerating");
        } else {
            Nourished.LOGGER.info("[NutrientRegistry] nutrients.json schema mismatch detected — regenerating");
        }
        Files.deleteIfExists(file);
        if (writeDefaultsIfPossible(file)) {
            Nourished.LOGGER.info("[NutrientRegistry] Wrote updated nutrients.json");
        }
    }

    private static boolean isInvalidConfig(JsonArray arr) {
        if (arr == null || arr.isEmpty()) {
            return true;
        }
        return isSchemaMismatch(arr);
    }

    private static boolean isSchemaMismatch(JsonArray arr) {
        List<String> mismatches = new ArrayList<>();
        for (JsonElement el : arr) {
            JsonObject obj = el.getAsJsonObject();
            List<String> missing = REQUIRED_FIELDS.stream()
                    .filter(field -> !obj.has(field))
                    .toList();
            if (missing.isEmpty()) {
                continue;
            }

            String key = obj.has("key") ? obj.get("key").getAsString() : "<missing key>";
            mismatches.add("entry '" + key + "': missing " + missing);
        }

        if (FeatureFlagCache.enableDebugLogging()) {
            for (String mismatch : mismatches) {
                Nourished.LOGGER.debug("[NutrientRegistry] nutrients.json schema mismatch: {}", mismatch);
            }
        }
        return !mismatches.isEmpty();
    }

    static boolean writeDefaultsIfPossible(Path file) throws IOException {
        List<NutrientDef> defaults = NutrientDefaults.loadBundledDefaults();
        if (defaults.isEmpty()) {
            Nourished.LOGGER.error(
                    "[NutrientRegistry] Bundled nutrient definitions unavailable — refusing to write empty nutrients.json");
            NourishedDiagnostics.report("Bundled nutrient definitions unavailable", f -> f
                    .component("NutrientRegistry")
                    .subsystem("config")
                    .category(FailureCategory.DATA_LOADING)
                    .context("file", "nutrients.json"));
            return false;
        }
        writeNutrientsToPath(file, defaults);
        return true;
    }

    private static void writeNutrientsToPath(Path file, List<NutrientDef> nutrients) throws IOException {
        if (nutrients.isEmpty()) {
            throw new IOException("refusing to write empty nutrients.json");
        }
        JsonArray arr = new JsonArray();
        for (NutrientDef def : nutrients) {
            JsonObject obj = new JsonObject();
            obj.addProperty("key", def.key());
            obj.addProperty("display_name", def.displayName());
            obj.addProperty("color", def.color());
            obj.addProperty("tooltip_color", def.tooltipColor());
            obj.addProperty("default_decay_rate", def.defaultDecayRate());
            obj.addProperty("critical_threshold", def.criticalThreshold());
            obj.addProperty("low_threshold", def.lowThreshold());
            obj.addProperty("excess_threshold", def.excessThreshold());
            obj.addProperty("beneficial", def.beneficial());
            obj.addProperty("icon", def.icon());
            JsonArray tags = new JsonArray();
            for (String t : def.tags()) {
                tags.add(t);
            }
            obj.add("tags", tags);
            arr.add(obj);
        }
        MarieValidation.assertPathUnder(file, NourishedConfigPaths.root(), "NutrientRegistry");
        try (Writer w = Files.newBufferedWriter(file)) {
            GSON.toJson(arr, w);
        }
    }

    static void repairConfigFile(Path file) {
        if (NutrientRegistry.INSTANCE.size() == 0) {
            return;
        }
        try {
            if (Files.exists(file) && !isInvalidConfig(readConfigArray(file))) {
                return;
            }
            writeNutrientsToPath(file, NutrientRegistry.INSTANCE.values());
            Nourished.LOGGER.info("[NutrientRegistry] Repaired nutrients.json on disk ({} entries)", NutrientRegistry.INSTANCE.size());
        } catch (IOException e) {
            Nourished.LOGGER.error("[NutrientRegistry] Failed to repair nutrients.json", e);
            NourishedDiagnostics.configFile("NutrientRegistry", "nutrients.json", "repair", e);
        }
    }

    static JsonArray readConfigArray(Path file) throws IOException {
        try (Reader r = Files.newBufferedReader(file)) {
            return GSON.fromJson(r, JsonArray.class);
        }
    }
}
