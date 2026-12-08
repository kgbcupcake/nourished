package dev.maire.nourished.core.nutrition;

import dev.maire.nourished.core.Nourished;
import dev.marie.framework.color.ColorKey;
import dev.marie.framework.color.MarieColors;
import dev.marie.framework.tooltips.TooltipMessageRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/** Lang/tooltip resolution for nutrient labels and diet-screen tooltips. */
final class NutrientText {

    private NutrientText() {
    }

    static String getLabel(String key) {
        String translationKey = Nourished.MODID + ".screen.diet.bar." + key;
        String translated = Component.translatable(translationKey).getString();
        if (!translated.equals(translationKey)) {
            return translated;
        }
        return NutrientRegistry.getDisplayName(key);
    }

    static Component getLabelComponent(String key) {
        String translationKey = Nourished.MODID + ".screen.diet.bar." + key;
        String translated = Component.translatable(translationKey).getString();
        if (!translated.equals(translationKey)) {
            return Component.translatable(translationKey);
        }
        return Component.literal(NutrientRegistry.getDisplayName(key));
    }

    static String getTooltip(String key) {
        String translationKey = Nourished.MODID + ".screen.diet.tooltip." + key;
        String translated = Component.translatable(translationKey).getString();
        if (!translated.equals(translationKey)) {
            return translated;
        }
        Optional<String> override = TooltipMessageRegistry.get(Nourished.MODID, key);
        if (override.isPresent()) {
            return override.get();
        }
        return missingTooltipMessage(key, translationKey);
    }

    static Component getTooltipComponent(String key) {
        String translationKey = Nourished.MODID + ".screen.diet.tooltip." + key;
        String translated = Component.translatable(translationKey).getString();
        if (!translated.equals(translationKey)) {
            return styleTooltip(Component.translatable(translationKey), key);
        }
        Optional<String> override = TooltipMessageRegistry.get(Nourished.MODID, key);
        if (override.isPresent()) {
            return styleTooltip(Component.literal(override.get()), key);
        }
        return Component.literal(missingTooltipMessage(key, translationKey));
    }

    private static String missingTooltipMessage(String key, String translationKey) {
        return "No tooltip set for '" + key + "' — add a '" + translationKey
                + "' lang entry, or a \"" + key + "\" entry under \"byKey\" in config/"
                + Nourished.MODID + "/tooltips/tooltip_messages.json.";
    }

    private static Component styleTooltip(Component base, String key) {
        int argb = MarieColors.resolveColor(ColorKey.of(
                ResourceLocation.fromNamespaceAndPath(Nourished.MODID, "tooltip." + key)));
        return base.copy().withStyle(style -> style.withColor(TextColor.fromRgb(argb & 0xFFFFFF)));
    }
}
