package dev.maire.nourished.client.config;

import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.core.effect.EffectRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

final class EffectCardActions {
    private EffectCardActions() {
    }

    static boolean unsignedIntFilter(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    static String editorNormalizedEffectId(String raw) {
        String id = raw == null ? "" : raw.trim();
        while (id.startsWith("/")) {
            id = id.substring(1);
        }
        if (id.isEmpty()) {
            return "minecraft:slowness";
        }
        if (id.indexOf(':') < 0) {
            return "minecraft:" + id;
        }
        return id;
    }

    static boolean isValidEffectId(String raw) {
        String id = raw == null ? "" : raw.trim();
        if (id.isEmpty() || id.startsWith("/") || id.indexOf(':') < 0) {
            return false;
        }
        try {
            ResourceLocation.parse(id);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    static void preview(EffectCard card) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!card.isEffectIdValid()) {
            return;
        }
        ResourceLocation rl;
        try {
            rl = ResourceLocation.parse(card.effectEdit.getValue().trim());
        } catch (Exception e) {
            return;
        }
        BuiltInRegistries.MOB_EFFECT.getHolder(rl).ifPresent(holder ->
                EffectPreview.show(holder, 5 * 20, card.parseAmplifier()));
    }

    static void save(EffectCard card) {
        if (!card.isEffectIdValid()) {
            return;
        }
        EffectBuilderWidget host = card.host;
        int listIndex = card.listIndex;
        EffectRegistry.EffectDef updated = card.buildDef();
        boolean wasExpanded = card.expanded;
        host.cards.set(listIndex, new EffectCard(host, updated, listIndex));
        host.cards.get(listIndex).expanded = wasExpanded;
        List<EffectRegistry.EffectDef> all = new ArrayList<>();
        for (EffectCard c : host.cards) {
            all.add(c.buildDef());
        }
        try {
            EffectRegistry.saveAll(all);
        } catch (Exception e) {
            Nourished.LOGGER.error("Failed to save effects.json", e);
            NourishedDiagnostics.configFile("EffectCard", "effects.json", "save", e);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().addToast(new EffectBuilderWidget.EffectSavedToast(updated.id()));
        host.hideSuggestions();
        host.requestRebuildFromCard();
    }
}
