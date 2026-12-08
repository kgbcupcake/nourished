package dev.maire.nourished.core.nutrition;

import dev.marie.framework.api.ApiStatus;
import dev.marie.framework.api.value.ValueDefinition;
import dev.maire.nourished.core.Nourished;
import dev.marie.framework.registry.AbstractRegistry;
import dev.marie.framework.util.MarieResourceLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Loads nutrient definitions from config/nourished/nutrition/nutrients.json.
 * Writes a default file on first run. Call {@link #loadDefinitions()} before config spec
 * construction; call {@link #syncAndFreeze()} during common setup to publish into
 * {@link dev.marie.framework.api.registry.ValueRegistry}. {@link #load()} runs both phases for lifecycle/reload callers.
 * <p>
 * <b>Priority / Override Stack (lowest to highest):</b>
 * <ol>
 *   <li>Bundled built-in defaults (the five built-in nutrient resources)</li>
 *   <li>config/nourished/nutrition/nutrients.json (hand-editable; written on first run)</li>
 *   <li>data/nourished/config/nutrients.json (datapack override, see {@link #loadFromDatapack})</li>
 *   <li>KubeJS runtime registration (highest — see {@link #registerExternal})</li>
 * </ol>
 * Externally-registered (KubeJS) entries are tracked separately in
 * {@code EXTERNALLY_REGISTERED} so they survive reload() cycles that
 * repopulate from disk, matching the pattern established in NutrientCurveRegistry.
 */
@ApiStatus.Internal
public class NutrientRegistry {

    public record NutrientDef(
            String key,
            String displayName,
            int color,
            int tooltipColor,
            float defaultDecayRate,
            float criticalThreshold,
            float lowThreshold,
            float excessThreshold,
            String icon,
            List<String> tags,
            boolean beneficial
    ) {
        public static NutrientDef fromDefinition(ValueDefinition definition) {
            String key = Objects.requireNonNull(definition.getId(), "definition id");
            String icon = definition.getIcon() != null ? definition.getIcon() : NutrientDefaults.resolveIcon(key);
            List<String> tags = !definition.getTags().isEmpty()
                    ? definition.getTags()
                    : List.of(Nourished.MODID + ":nutrients/" + key);
            return new NutrientDef(
                    key,
                    definition.getDisplayName(),
                    definition.getColor(),
                    definition.getTooltipColor(),
                    definition.getDefaultDecayRate(),
                    definition.getCriticalThreshold(),
                    definition.getLowThreshold(),
                    definition.getExcessThreshold(),
                    icon,
                    tags,
                    definition.isBeneficial()
            );
        }

        public static NutrientDef fromConfig(String key, String icon, List<String> tags) {
            return new NutrientDef(
                    key,
                    key,
                    NutrientDefaults.DEFAULT_COLOR,
                    NutrientDefaults.DEFAULT_COLOR,
                    NutrientDefaults.DEFAULT_DECAY_RATE,
                    NutrientDefaults.DEFAULT_CRITICAL_THRESHOLD,
                    NutrientDefaults.DEFAULT_LOW_THRESHOLD,
                    NutrientDefaults.DEFAULT_EXCESS_THRESHOLD,
                    icon,
                    tags,
                    true
            );
        }

        public ValueDefinition toValueDefinition() {
            return ValueDefinition.builder(key)
                    .displayName(displayName)
                    .color(color)
                    .tooltipColor(tooltipColor)
                    .defaultDecayRate(defaultDecayRate)
                    .criticalThreshold(criticalThreshold)
                    .lowThreshold(lowThreshold)
                    .excessThreshold(excessThreshold)
                    .beneficial(beneficial)
                    .icon(icon)
                    .tags(tags)
                    .build();
        }
    }

    /** See {@link #getIconItem(String)}. Keyed by icon id string (e.g. {@code "minecraft:apple"}), not nutrient key. */
    private static final Map<String, Item> ICON_ITEM_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    static final class Core extends AbstractRegistry<String, NutrientDef> {
        Core() {
            super("NutrientRegistry");
        }
    }

    static final Core INSTANCE = new Core();

    private static volatile boolean bootstrapped = false;

    static final Map<String, NutrientDef> EXTERNALLY_REGISTERED = new java.util.concurrent.ConcurrentHashMap<>();

    // ── Public API ────────────────────────────────────────────────────────────

    /** Ordered list of nutrient keys (insertion order = display order). */
    public static List<String> getKeys() {
        return INSTANCE.keys();
    }

    /** Item ID string for the nutrient's icon, e.g. {@code "minecraft:carrot"}. */
    public static String getIcon(String key) {
        NutrientDef def = INSTANCE.get(key);
        if (def != null && def.icon() != null && !def.icon().isBlank()) {
            return def.icon();
        }
        return NutrientDefaults.fallbackIconForKey(key);
    }

    /**
     * Resolves the {@link Item} backing a nutrient's icon, e.g. {@code minecraft:carrot} -&gt;
     * {@link net.minecraft.world.item.Items#CARROT}. Parses/looks up {@link #getIcon(String)}'s
     * result exactly once per distinct icon id string and caches the result forever, rather than
     * re-parsing a {@link ResourceLocation} and querying {@link BuiltInRegistries#ITEM} on every HUD
     * frame for every visible bar (the previous behavior of {@code NutrientBarComponent}/{@code
     * HudDrawHelpers#renderIcon}). The cache is keyed by icon id string, not nutrient key, so a
     * config/datapack reload that changes a nutrient's icon id is picked up immediately (the new id
     * simply misses the cache once) while an unchanged id never re-parses.
     * Falls back to {@link Items#APPLE} for a null, malformed, or unregistered id — same fallback
     * {@link #getIcon(String)}'s callers already applied per-call before this cache existed.
     */
    public static Item getIconItem(String key) {
        String iconId = getIcon(key);
        return ICON_ITEM_CACHE.computeIfAbsent(iconId, id -> {
            ResourceLocation loc = ResourceLocation.tryParse(id);
            return loc == null ? Items.APPLE : BuiltInRegistries.ITEM.getOptional(loc).orElse(Items.APPLE);
        });
    }

    /** Food tags that map to this nutrient. */
    public static List<String> getTags(String key) {
        NutrientDef def = INSTANCE.get(key);
        return def != null ? def.tags() : List.of();
    }

    /** Display name from nutrients.json, or the key if unknown. */
    public static String getDisplayName(String key) {
        NutrientDef def = INSTANCE.get(key);
        if (def != null && def.displayName() != null && !def.displayName().isBlank()) {
            return def.displayName();
        }
        return key;
    }

    /**
     * Localized HUD label when a lang entry exists; otherwise {@link #getDisplayName(String)}.
     */
    public static String getLabel(String key) {
        return NutrientText.getLabel(key);
    }

    /** Same resolution as {@link #getLabel(String)}, as a chat component. */
    public static Component getLabelComponent(String key) {
        return NutrientText.getLabelComponent(key);
    }

    /**
     * Localized diet-screen tooltip when a lang entry exists; otherwise a MarieLib
     * {@link dev.marie.framework.tooltips.TooltipMessageRegistry} override for {@code key}; otherwise a fallback message.
     */
    public static String getTooltip(String key) {
        return NutrientText.getTooltip(key);
    }

    /**
     * Same resolution as {@link #getTooltip(String)}, as a chat component. Content resolved from
     * the lang entry or {@link dev.marie.framework.tooltips.TooltipMessageRegistry} is styled with the "tooltip.&lt;key&gt;"
     * {@link dev.marie.framework.color.ColorKey}; the missing-tooltip fallback message stays unstyled.
     */
    public static Component getTooltipComponent(String key) {
        return NutrientText.getTooltipComponent(key);
    }

    /** All registered nutrient definitions in order. */
    public static List<NutrientDef> getAll() {
        return INSTANCE.values();
    }

    /**
     * Returns whether a nutrient is beneficial (high values are good).
     * When false, high values are treated as bad.
     * <p>
     * Note: This flag affects display/threshold interpretation only (HUD colors,
     * critical toasts, tooltips). It does NOT affect effect triggers — modpack makers
     * control those via explicit trigger types (above, below, all_above, etc.) in effects JSON.
     *
     * @param key the nutrient key
     * @return {@code true} if high values are good, {@code false} if high values are bad;
     *         defaults to {@code true} if the nutrient is not found
     */
    public static boolean isBeneficial(String key) {
        NutrientDef def = INSTANCE.get(key);
        return def == null || def.beneficial();
    }

    public static void registerExternal(ValueDefinition definition) {
        NutrientLoader.registerExternal(definition);
    }

    // ── Loading ───────────────────────────────────────────────────────────────

    /** Loads and parses nutrients.json into this registry without touching {@link dev.marie.framework.api.registry.ValueRegistry}. */
    public static void loadDefinitions() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;
        NutrientLoader.doLoadDefinitions();
    }

    /** Publishes loaded nutrients into {@link dev.marie.framework.api.registry.ValueRegistry} and freezes it. */
    public static void syncAndFreeze() {
        NutrientValueSync.syncToValueRegistry();
    }

    /**
     * Publishes currently-loaded nutrient definitions into {@link dev.marie.framework.api.registry.ValueRegistry} without
     * freezing it. Call immediately after {@link #loadDefinitions()} in the mod constructor so
     * KubeJS startup scripts (which run before FMLCommonSetupEvent) can pass requireValueKey
     * checks for built-in and previously-persisted nutrients. syncAndFreeze() still runs later
     * at common setup and is idempotent against this — it resets and re-populates from the same
     * NutrientRegistry source before freezing.
     */
    public static void syncToValueRegistryUnfrozen() {
        NutrientValueSync.syncToValueRegistryUnfrozen();
    }

    public static void load() {
        loadDefinitions();
        syncAndFreeze();
        NutrientConfigIO.writeReadme();
    }

    /**
     * Re-reads nutrients.json from disk. Tag-based classifications are synced separately on
     * {@link net.neoforged.neoforge.event.TagsUpdatedEvent} once item tags are bound.
     */
    public static void reload() {
        Nourished.LOGGER.info("[NutrientRegistry] Reloading nutrients.json");
        NutrientLoader.doLoadDefinitions();
        syncAndFreeze();
    }

    public static void loadFromDatapack(ResourceManager resourceManager) {
        MarieResourceLoader.loadFromModConfig(
                resourceManager,
                "config/nutrients.json",
                NutrientLoader::parseFromReader,
                NutrientRegistry::load,
                "[NutrientRegistry] Loaded from datapack override",
                "[NutrientRegistry] Failed to load from datapack, falling back to config folder",
                "[NutrientRegistry] Loaded from config folder"
        );
        syncAndFreeze();
        NutrientLoader.reapplyExternals();
    }

    /**
     * Persists the in-memory registry to config/nourished/nutrition/nutrients.json — excluding
     * {@link #EXTERNALLY_REGISTERED} (KubeJS/addon) entries, which belong at the top of the
     * priority stack precisely so they're re-applied fresh from whichever mods/scripts are
     * actually present each launch, not frozen into this hand-editable file: baking one in here
     * would make it survive its contributing addon being removed, since the config parser can no
     * longer tell an addon-sourced entry apart from a built-in or player-added one once it's on
     * disk.
     */
    public static void save() {
        NutrientConfigIO.save();
    }

    /**
     * Registers nutrient tag matches into {@link dev.marie.framework.runtime.SourceRegistry}.
     * Must be called after item tags are bound (see {@code NourishedTagsHandler}).
     */
    public static void registerClassificationsFromTags() {
        NutrientValueSync.registerClassificationsFromTags();
    }
}
