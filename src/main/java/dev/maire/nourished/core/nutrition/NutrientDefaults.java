package dev.maire.nourished.core.nutrition;

import com.google.gson.JsonObject;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.nutrition.NutrientRegistry.NutrientDef;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Bundled built-in nutrient defaults, icon fallbacks and legacy color repair. */
final class NutrientDefaults {

    static final int DEFAULT_COLOR = 0xFFFFFFFF;
    static final float DEFAULT_DECAY_RATE = 0f;
    static final float DEFAULT_CRITICAL_THRESHOLD = 0f;
    static final float DEFAULT_LOW_THRESHOLD = 0f;
    static final float DEFAULT_EXCESS_THRESHOLD = 1f;

    private static final String DEFAULT_ICON = "minecraft:apple";
    private static final Map<String, String> ICON_FALLBACKS = Map.of(
            "fruits", "minecraft:apple",
            "vegetables", "minecraft:carrot",
            "proteins", "minecraft:cooked_beef",
            "grains", "minecraft:wheat",
            "dairy", "minecraft:milk_bucket"
    );
    private static final Set<String> BUILTIN_NUTRIENT_KEYS = Set.of(
            "fruits",
            "vegetables",
            "proteins",
            "grains",
            "dairy"
    );
    private static final String[] DEFAULT_NUTRIENT_RESOURCES = {
            "fruits",
            "vegetables",
            "proteins",
            "grains",
            "dairy"
    };
    private static volatile Map<String, Integer> bundledBuiltinColorCache;

    private NutrientDefaults() {
    }

    /**
     * Replaces the old broken bundled default ({@code 0xFFFFFFFF}) with the corrected bundled color
     * for the five built-in nutrient keys only; all other keys and colors are unchanged.
     */
    static int repairLegacyBuiltinColor(String key, int color) {
        if (color != DEFAULT_COLOR || !BUILTIN_NUTRIENT_KEYS.contains(key)) {
            return color;
        }
        Integer bundledColor = bundledBuiltinColorsByKey().get(key);
        return bundledColor != null ? bundledColor : color;
    }

    private static Map<String, Integer> bundledBuiltinColorsByKey() {
        Map<String, Integer> cached = bundledBuiltinColorCache;
        if (cached != null) {
            return cached;
        }
        Map<String, Integer> colors = new java.util.HashMap<>();
        for (NutrientDef def : loadBundledDefaults()) {
            colors.put(def.key(), def.color());
        }
        bundledBuiltinColorCache = Map.copyOf(colors);
        return bundledBuiltinColorCache;
    }

    static String resolveIcon(String key) {
        String normalizedKey = Objects.requireNonNull(key, "key");
        ResourceLocation candidate = ResourceLocation.tryParse(normalizedKey);
        if (candidate != null && BuiltInRegistries.ITEM.containsKey(candidate)) {
            return candidate.toString();
        }
        ResourceLocation minecraftCandidate = ResourceLocation.tryParse("minecraft:" + normalizedKey);
        if (minecraftCandidate != null && BuiltInRegistries.ITEM.containsKey(minecraftCandidate)) {
            return minecraftCandidate.toString();
        }
        return fallbackIconForKey(normalizedKey);
    }

    static String fallbackIconForKey(String key) {
        return ICON_FALLBACKS.getOrDefault(key, DEFAULT_ICON);
    }

    private static String bundledNutrientResource(String nutrientId) {
        return "/data/" + Nourished.MODID + "/" + Nourished.MODID + "/nutrients/" + nutrientId + ".json";
    }

    static List<NutrientDef> loadBundledDefaults() {
        List<NutrientDef> defaults = new ArrayList<>();
        for (String path : DEFAULT_NUTRIENT_RESOURCES) {
            String resource = bundledNutrientResource(path);
            try (InputStream in = NutrientRegistry.class.getResourceAsStream(resource)) {
                if (in == null) {
                    Nourished.LOGGER.warn("[NutrientRegistry] Missing bundled nutrient resource: {}", resource);
                    continue;
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    JsonObject obj = NutrientConfigIO.GSON.fromJson(reader, JsonObject.class);
                    if (obj == null) {
                        continue;
                    }
                    String key = path;
                    String displayName = obj.has("display_name") ? obj.get("display_name").getAsString() : key;
                    int color = obj.has("color") ? obj.get("color").getAsInt() : DEFAULT_COLOR;
                    int tooltipColor = obj.has("tooltip_color") ? obj.get("tooltip_color").getAsInt() : DEFAULT_COLOR;
                    float defaultDecayRate = obj.has("default_decay_rate") ? obj.get("default_decay_rate").getAsFloat() : DEFAULT_DECAY_RATE;
                    float criticalThreshold = obj.has("critical_threshold") ? obj.get("critical_threshold").getAsFloat() : DEFAULT_CRITICAL_THRESHOLD;
                    float lowThreshold = obj.has("low_threshold") ? obj.get("low_threshold").getAsFloat() : DEFAULT_LOW_THRESHOLD;
                    float excessThreshold = obj.has("excess_threshold") ? obj.get("excess_threshold").getAsFloat() : DEFAULT_EXCESS_THRESHOLD;
                    boolean beneficial = !obj.has("beneficial") || obj.get("beneficial").getAsBoolean();
                    String icon = obj.has("icon") ? obj.get("icon").getAsString() : resolveIcon(key);
                    List<String> tags = List.of(Nourished.MODID + ":nutrients/" + key);
                    defaults.add(new NutrientDef(key, displayName, color, tooltipColor, defaultDecayRate, criticalThreshold, lowThreshold, excessThreshold, icon, tags, beneficial));
                }
            } catch (IOException e) {
                Nourished.LOGGER.warn("[NutrientRegistry] Failed to load bundled nutrient {}: {}", path, e.getMessage());
            }
        }
        return defaults;
    }
}
