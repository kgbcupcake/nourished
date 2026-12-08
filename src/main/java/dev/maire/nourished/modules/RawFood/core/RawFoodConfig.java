package dev.maire.nourished.modules.RawFood.core;

import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.config.NourishedConfigPaths;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import dev.marie.framework.api.ApiStatus;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.tags.NourishedItemTags;
import dev.marie.framework.util.MarieRegistryUtils;
import dev.marie.framework.util.MarieResourceLoader;
import dev.maire.nourished.modules.RawFood.rawInfo.CookednessResolver;
import dev.maire.nourished.modules.RawFood.rawInfo.RawFoodResistanceConfig;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@ApiStatus.Internal
public class RawFoodConfig {

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final String DEFAULT_RESOURCE_PATH = "/data/" + Nourished.MODID + "/config/raw_food.json";

    static final Map<RawSeverity, RawFoodTierDef> TIERS = new EnumMap<>(RawSeverity.class);
    static final Map<String, RawSeverity> TOKEN_MAP = new LinkedHashMap<>();
    static final Map<RawSeverity, RawFoodResistanceConfig> RESISTANCE_CONFIGS = new EnumMap<>(RawSeverity.class);

    static int memorySecs = 120;

    // ── Gut Config ────────────────────────────────────────────────────────────
    static int gutTickInterval = 100;
    static float baseRecoveryRate = 0.001f;
    static float cookedFoodRecoveryRate = 0.02f;
    static float diversityThreshold = 0.6f;
    static float diversityBonusRate = 0.0005f;
    static float sensitivityDecayRate = 0.0002f;
    static float maxSensitivityMultiplier = 2.0f;
    static float sensitivityIncrementPerRawEat = 0.05f;

    private RawFoodConfig() {}

    public static RawSeverity classify(ItemStack stack) {
        if (stack.is(NourishedItemTags.rawSourceFine())) {
            return RawSeverity.FINE;
        }
        if (stack.is(NourishedItemTags.rawSourceMild())) {
            return RawSeverity.MILD;
        }
        if (stack.is(NourishedItemTags.rawSourceMedium())) {
            return RawSeverity.MEDIUM;
        }
        if (stack.is(NourishedItemTags.rawSourceSevere())) {
            return RawSeverity.SEVERE;
        }

        String itemPath = MarieRegistryUtils.itemKey(stack).getPath().toLowerCase(Locale.ROOT);
        return classifyByTokens(itemPath, "");
    }

    /**
     * Classifies severity by token matching against item path and display name.
     * Returns FINE if no tokens match.
     * Called by RawFoodClassifier as a fallback for items not in the scanner cache.
     *
     * @param itemPath    the item registry path (e.g. "beef", "porkchop")
     * @param displayName lowercased display name (e.g. "raw beef")
     * @return the matched severity, or FINE if no match
     */
    public static RawSeverity classifyByTokens(String itemPath, String displayName) {
        for (Map.Entry<String, RawSeverity> entry : TOKEN_MAP.entrySet()) {
            String token = entry.getKey();
            if (displayName.contains(token) || itemPath.contains(token)) {
                return entry.getValue();
            }
        }
        return RawSeverity.FINE;
    }

    public static RawFoodTierDef getTier(RawSeverity severity) {
        return TIERS.getOrDefault(severity, fallbackTier(severity));
    }

    public static RawFoodResistanceConfig getResistanceConfig(RawSeverity severity) {
        return RESISTANCE_CONFIGS.getOrDefault(severity, RawFoodResistanceConfig.EMPTY);
    }

    public static int memorySecs() {
        return memorySecs;
    }

    public static void setMemorySecs(int value) {
        memorySecs = Math.max(0, value);
    }

    public static void setDurationTicks(RawSeverity severity, int durationTicks) {
        RawFoodTierDef tier = getTier(severity);
        setTier(severity, new RawFoodTierDef(
                tier.effectPool(),
                Math.max(0, durationTicks),
                tier.amplifier(),
                tier.nutrientPenalty(),
                tier.missedOpportunityMultiplier()
        ));
    }

    public static void setNutrientPenalty(RawSeverity severity, float nutrientPenalty) {
        RawFoodTierDef tier = getTier(severity);
        setTier(severity, new RawFoodTierDef(
                tier.effectPool(),
                tier.durationTicks(),
                tier.amplifier(),
                nutrientPenalty,
                tier.missedOpportunityMultiplier()
        ));
    }

    public static void setMissedOpportunityMultiplier(RawSeverity severity, float missedOpportunityMultiplier) {
        RawFoodTierDef tier = getTier(severity);
        setTier(severity, new RawFoodTierDef(
                tier.effectPool(),
                tier.durationTicks(),
                tier.amplifier(),
                tier.nutrientPenalty(),
                missedOpportunityMultiplier
        ));
    }

    private static void setTier(RawSeverity severity, RawFoodTierDef tier) {
        TIERS.put(severity, tier);
    }

    // ── Gut Config Getters ────────────────────────────────────────────────────

    public static int gutTickInterval() {
        return gutTickInterval;
    }

    public static float baseRecoveryRate() {
        return baseRecoveryRate;
    }

    public static float cookedFoodRecoveryRate() {
        return cookedFoodRecoveryRate;
    }

    public static float diversityThreshold() {
        return diversityThreshold;
    }

    public static float diversityBonusRate() {
        return diversityBonusRate;
    }

    public static float sensitivityDecayRate() {
        return sensitivityDecayRate;
    }

    public static float maxSensitivityMultiplier() {
        return maxSensitivityMultiplier;
    }

    public static float sensitivityIncrementPerRawEat() {
        return sensitivityIncrementPerRawEat;
    }

    /**
     * Returns true if any of the provided tokens maps to the given severity.
     * Tokens are matched case-insensitively.
     */
    public static boolean hasAnyToken(RawSeverity severity, Collection<String> tokens) {
        for (String token : tokens) {
            String normalized = token.toLowerCase(Locale.ROOT);
            RawSeverity mapped = TOKEN_MAP.get(normalized);
            if (mapped == severity) {
                return true;
            }
        }
        return false;
    }

    public static void load() {
        Path configDir = NourishedConfigPaths.root();
        Path file = NourishedConfigPaths.rawFood();

        resetToEmpty();
        CookednessResolver.invalidate();
        try {
            parseBundledDefaults();
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                RawFoodConfigWriter.writeDefaults(file);
                Nourished.LOGGER.info("[RawFoodConfig] Wrote default raw_food.json");
            } else {
                parse(file);
            }
            ensureAllTiers();
            Nourished.LOGGER.info("[RawFoodConfig] Loaded {} raw food tiers and {} tokens from config stack", TIERS.size(), TOKEN_MAP.size());
        } catch (IOException e) {
            Nourished.LOGGER.error("[RawFoodConfig] Failed to load raw_food.json, using built-in defaults", e);
            NourishedDiagnostics.configFile("RawFoodConfig", "raw_food.json", "load", e);
            loadDefaults();
        }

        try {
            Path readmeDir = NourishedConfigPaths.readme();
            Files.createDirectories(readmeDir);
            RawFoodConfigWriter.writeReadmeIfAbsent(readmeDir);
        } catch (IOException e) {
            Nourished.LOGGER.warn("[RawFoodConfig] Failed to write RAW_FOOD_README.md", e);
        }
    }

    public static void loadFromDatapack(ResourceManager resourceManager) {
        MarieResourceLoader.loadFromModConfig(
                resourceManager,
                "config/raw_food.json",
                reader -> {
                    load();
                    RawFoodConfigParser.parseFromReader(reader);
                    ensureAllTiers();
                    return true;
                },
                RawFoodConfig::load,
                "[RawFoodConfig] Loaded from datapack override",
                "[RawFoodConfig] Failed to load from datapack, falling back to config folder",
                "[RawFoodConfig] Loaded from config folder"
        );
    }

    public static void reload() {
        Nourished.LOGGER.info("[RawFoodConfig] Reloading raw_food.json");
        load();
    }

    public static void save() {
        Path configDir = NourishedConfigPaths.root();
        Path file = NourishedConfigPaths.rawFood();
        ensureAllTiers();
        try {
            Files.createDirectories(file.getParent());
            RawFoodConfigWriter.writeCurrent(file);
            Nourished.LOGGER.info("[RawFoodConfig] Saved raw_food.json");
        } catch (IOException e) {
            Nourished.LOGGER.error("[RawFoodConfig] Failed to save raw_food.json", e);
            NourishedDiagnostics.configFile("RawFoodConfig", "raw_food.json", "save", e);
        }
    }

    private static void parse(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file)) {
            RawFoodConfigParser.parseFromReader(reader);
        }
    }

    private static void parseBundledDefaults() throws IOException {
        try (InputStream in = RawFoodConfig.class.getResourceAsStream(DEFAULT_RESOURCE_PATH)) {
            if (in == null) {
                registerFallbackDefaults();
                return;
            }
            try (Reader reader = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)) {
                RawFoodConfigParser.parseFromReader(reader);
            }
        }
    }

    private static void loadDefaults() {
        resetToEmpty();
        try {
            parseBundledDefaults();
        } catch (IOException e) {
            Nourished.LOGGER.warn("[RawFoodConfig] Failed to load bundled raw food defaults: {}", e.getMessage());
            registerFallbackDefaults();
        }
        ensureAllTiers();
    }

    private static void resetToEmpty() {
        TIERS.clear();
        TOKEN_MAP.clear();
        RESISTANCE_CONFIGS.clear();
        memorySecs = 120;
        // Reset gut config to defaults
        gutTickInterval = 100;
        baseRecoveryRate = 0.001f;
        cookedFoodRecoveryRate = 0.02f;
        diversityThreshold = 0.6f;
        diversityBonusRate = 0.0005f;
        sensitivityDecayRate = 0.0002f;
        maxSensitivityMultiplier = 2.0f;
        sensitivityIncrementPerRawEat = 0.05f;
    }

    private static void ensureAllTiers() {
        for (RawSeverity severity : RawSeverity.values()) {
            TIERS.putIfAbsent(severity, fallbackTier(severity));
        }
    }

    private static RawFoodTierDef fallbackTier(RawSeverity severity) {
        return switch (severity) {
            case FINE -> new RawFoodTierDef(List.of(), 0, 0, 0.0f, 0.0f);
            case MILD -> new RawFoodTierDef(List.of("minecraft:hunger"), 600, 0, -0.03f, 0.15f);
            case MEDIUM -> new RawFoodTierDef(List.of("minecraft:slowness", "minecraft:weakness"), 1200, 0, -0.05f, 0.35f);
            case SEVERE -> new RawFoodTierDef(List.of("minecraft:poison", "minecraft:nausea", "minecraft:blindness"), 1200, 1, -0.08f, 0.60f);
        };
    }

    private static void registerFallbackDefaults() {
        memorySecs = 120;
        TOKEN_MAP.put("fresh", RawSeverity.MILD);
        TOKEN_MAP.put("unripe", RawSeverity.MILD);
        TOKEN_MAP.put("raw", RawSeverity.MEDIUM);
        TOKEN_MAP.put("uncooked", RawSeverity.MEDIUM);
        TOKEN_MAP.put("rotten", RawSeverity.SEVERE);
        TOKEN_MAP.put("spoiled", RawSeverity.SEVERE);
        TOKEN_MAP.put("crude", RawSeverity.SEVERE);
        ensureAllTiers();
    }
}
