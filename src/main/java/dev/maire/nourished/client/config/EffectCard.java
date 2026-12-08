package dev.maire.nourished.client.config;

import dev.maire.nourished.core.effect.EffectRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Optional;

class EffectCard {
    final EffectBuilderWidget host;
    int listIndex;

    boolean expanded;
    final Button expandToggle;
    final EditBox ruleIdEdit;
    final EditBox effectEdit;
    final Button nutrientButton;
    final Button triggerButton;
    final EffectBuilderWidget.ThresholdSlider thresholdSlider;
    final EffectBuilderWidget.ThresholdSlider thresholdMaxSlider;
    final EditBox amplifierEdit;
    final EditBox durationEdit;
    final Button enabledButton;
    final Button ambientButton;
    final Button showParticlesButton;
    final Button previewButton;
    final Button saveButton;
    final Button deleteButton;

    String nutrientValue;
    String triggerValue;
    boolean enabledValue;
    boolean ambientValue;
    boolean showParticlesValue;

    int lastEffectEditX;
    int lastEffectEditY;
    int lastEffectEditW;

    EffectCard(EffectBuilderWidget host, EffectRegistry.EffectDef def, int listIndex) {
        this.host = host;
        this.listIndex = listIndex;
        this.expanded = false;
        this.nutrientValue = def.nutrient();
        this.triggerValue = def.trigger();
        this.enabledValue = def.enabled();
        this.ambientValue = def.ambient();
        this.showParticlesValue = def.showParticles();
        if (this.nutrientValue == null || this.nutrientValue.isBlank()) {
            this.nutrientValue = "all";
        }
        Minecraft mc = Minecraft.getInstance();
        this.expandToggle = Button.builder(Component.empty(), b -> {
            expanded = !expanded;
            if (!expanded) {
                host.hideSuggestions();
            }
            host.requestRebuildFromCard();
        }).bounds(0, 0, 20, EffectBuilderWidget.BTN_H).build();

        this.ruleIdEdit = new EditBox(mc.font, 0, 0, 120, EffectBuilderWidget.EDIT_H, Component.translatable("config.nourished.effects.ruleId"));
        ruleIdEdit.setMaxLength(64);
        ruleIdEdit.setValue(def.id());
        ruleIdEdit.setHint(Component.translatable("config.nourished.effects.ruleId.hint"));

        this.effectEdit = new EditBox(mc.font, 0, 0, 160, EffectBuilderWidget.EDIT_H, Component.translatable("config.nourished.effects.mobEffect"));
        effectEdit.setMaxLength(128);
        effectEdit.setValue(EffectCardActions.editorNormalizedEffectId(def.effect()));
        effectEdit.setResponder(s -> host.refreshSuggestions(this));
        effectEdit.setHint(Component.translatable("config.nourished.effects.mobEffect.hint"));

        this.nutrientButton = Button.builder(Component.empty(), b -> cycleNutrient()).bounds(0, 0, 100, EffectBuilderWidget.BTN_H).build();
        this.triggerButton = Button.builder(Component.empty(), b -> cycleTrigger()).bounds(0, 0, 100, EffectBuilderWidget.BTN_H).build();
        updateNutrientLabel();
        updateTriggerLabel();

        this.thresholdSlider = new EffectBuilderWidget.ThresholdSlider(0, 0, 100, EffectBuilderWidget.BTN_H, def.threshold());
        this.thresholdMaxSlider = new EffectBuilderWidget.ThresholdSlider(0, 0, 100, EffectBuilderWidget.BTN_H, def.thresholdMax());
        if ("deficiency".equals(def.trigger())) {
            thresholdSlider.setTier((int) Math.round(def.threshold()));
        }

        this.amplifierEdit = new EditBox(mc.font, 0, 0, 48, EffectBuilderWidget.EDIT_H, Component.translatable("config.nourished.effects.amplifier"));
        amplifierEdit.setFilter(EffectCardActions::unsignedIntFilter);
        amplifierEdit.setValue(String.valueOf(def.amplifier()));

        this.durationEdit = new EditBox(mc.font, 0, 0, 72, EffectBuilderWidget.EDIT_H, Component.translatable("config.nourished.effects.duration"));
        durationEdit.setFilter(EffectCardActions::unsignedIntFilter);
        durationEdit.setValue(String.valueOf(def.durationTicks()));

        this.enabledButton = Button.builder(Component.empty(), b -> {
            enabledValue = !enabledValue;
            updateEnabledLabel();
        }).bounds(0, 0, 90, EffectBuilderWidget.BTN_H).build();
        updateEnabledLabel();
        this.ambientButton = Button.builder(Component.empty(), b -> {
            ambientValue = !ambientValue;
            updateAmbientLabel();
        }).bounds(0, 0, 90, EffectBuilderWidget.BTN_H).build();
        updateAmbientLabel();
        this.showParticlesButton = Button.builder(Component.empty(), b -> {
            showParticlesValue = !showParticlesValue;
            updateShowParticlesLabel();
        }).bounds(0, 0, 90, EffectBuilderWidget.BTN_H).build();
        updateShowParticlesLabel();

        this.previewButton = Button.builder(Component.translatable("config.nourished.effects.preview"), b -> EffectCardActions.preview(this))
                .bounds(0, 0, 72, EffectBuilderWidget.BTN_H).build();
        this.saveButton = Button.builder(Component.translatable("config.nourished.effects.save"), b -> EffectCardActions.save(this))
                .bounds(0, 0, 72, EffectBuilderWidget.BTN_H).build();
        this.deleteButton = Button.builder(Component.translatable("config.nourished.effects.delete"), b -> deleteSelf())
                .bounds(0, 0, 72, EffectBuilderWidget.BTN_H).build();
    }

    private void cycleNutrient() {
        List<String> opts = EffectNutrientOptions.forValue(nutrientValue);
        int i = Math.max(0, opts.indexOf(nutrientValue));
        nutrientValue = opts.get((i + 1) % opts.size());
        updateNutrientLabel();
    }

    private void cycleTrigger() {
        List<String> opts = List.of("below", "above", "all_above", "any_below", "between", "deficiency");
        int i = Math.max(0, opts.indexOf(triggerValue));
        triggerValue = opts.get((i + 1) % opts.size());
        thresholdSlider.setTierMode("deficiency".equals(triggerValue));
        updateTriggerLabel();
    }

    private void updateNutrientLabel() {
        nutrientButton.setMessage(Component.translatable("config.nourished.effects.nutrient", nutrientValue));
    }

    private void updateTriggerLabel() {
        triggerButton.setMessage(Component.translatable("config.nourished.effects.trigger", triggerValue));
    }

    private void updateEnabledLabel() {
        enabledButton.setMessage(Component.translatable(enabledValue ? "config.nourished.effects.enabled.on" : "config.nourished.effects.enabled.off"));
    }

    private void updateAmbientLabel() {
        ambientButton.setMessage(Component.literal("Ambient: " + (ambientValue ? "On" : "Off")));
    }

    private void updateShowParticlesLabel() {
        showParticlesButton.setMessage(Component.literal("Show particles: " + (showParticlesValue ? "On" : "Off")));
    }

    int rowHeight() {
        int h = expanded ? EffectCardRenderer.expandedHeight(this) : EffectBuilderWidget.COLLAPSED_H;
        if (expanded && host.suggestionCardIndex == listIndex && !host.suggestionBuffer.isEmpty()) {
            h += host.suggestionBuffer.size() * 11 + 8;
        }
        return h;
    }

    Optional<int[]> suggestionRect() {
        if (host.suggestionCardIndex != listIndex || !expanded) {
            return Optional.empty();
        }
        return Optional.of(new int[]{lastEffectEditX, lastEffectEditY + EffectBuilderWidget.EDIT_H + 2, lastEffectEditW});
    }

    void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float delta, boolean editable) {
        Minecraft mc = Minecraft.getInstance();
        if (!expanded) {
            hideInnerControls();
            expandToggle.setX(x);
            expandToggle.setY(y);
            String summary = "▶ " + summaryLine();
            String clipped = mc.font.plainSubstrByWidth(summary, Math.max(30, w - 14));
            expandToggle.setMessage(Component.literal(clipped));
            expandToggle.setWidth(w);
            expandToggle.active = editable;
            expandToggle.render(g, mouseX, mouseY, delta);
            return;
        }

        EffectCardRenderer.renderExpanded(this, g, x, y, w, mouseX, mouseY, delta, editable);
    }

    private String summaryLine() {
        String effectShort = effectEdit.getValue().trim();
        int colon = effectShort.indexOf(':');
        if (colon >= 0 && colon + 1 < effectShort.length()) {
            effectShort = effectShort.substring(colon + 1);
        }
        return ruleIdEdit.getValue() + " - " + effectShort + " (" + nutrientValue + ", " + triggerValue + ")";
    }

    boolean isEffectIdValid() {
        return EffectCardActions.isValidEffectId(effectEdit.getValue());
    }

    List<net.minecraft.client.gui.components.events.GuiEventListener> children() {
        return List.of(
                expandToggle,
                thresholdMaxSlider,
                ruleIdEdit,
                effectEdit,
                nutrientButton,
                triggerButton,
                thresholdSlider,
                amplifierEdit,
                durationEdit,
                enabledButton,
                ambientButton,
                showParticlesButton,
                previewButton,
                saveButton,
                deleteButton);
    }

    void hideButtons() {
        expandToggle.setY(-2000);
        hideInnerControls();
    }

    /** Removes stale hitboxes when collapsed or when the parent row scrolls off-screen. */
    private void hideInnerControls() {
        thresholdMaxSlider.setY(-2000);
        ruleIdEdit.setY(-2000);
        effectEdit.setY(-2000);
        nutrientButton.setY(-2000);
        triggerButton.setY(-2000);
        thresholdSlider.setY(-2000);
        amplifierEdit.setY(-2000);
        durationEdit.setY(-2000);
        enabledButton.setY(-2000);
        ambientButton.setY(-2000);
        showParticlesButton.setY(-2000);
        previewButton.setY(-2000);
        saveButton.setY(-2000);
        deleteButton.setY(-2000);
    }

    @SuppressWarnings("unchecked")
    List<net.minecraft.client.gui.narration.NarratableEntry> narratables() {
        return (List<net.minecraft.client.gui.narration.NarratableEntry>) (List<?>) children();
    }

    int parseAmplifier() {
        try {
            return Mth.clamp(Integer.parseInt(amplifierEdit.getValue().isEmpty() ? "0" : amplifierEdit.getValue()), 0, 4);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    int parseDurationTicks() {
        try {
            int v = Integer.parseInt(durationEdit.getValue().isEmpty() ? "20" : durationEdit.getValue());
            return Mth.clamp(v, 20, 72000);
        } catch (NumberFormatException e) {
            return 140;
        }
    }

    EffectRegistry.EffectDef buildDef() {
        String effectId = effectEdit.getValue().trim();
        return new EffectRegistry.EffectDef(
                ruleIdEdit.getValue().trim().isEmpty() ? "unnamed" : ruleIdEdit.getValue().trim(),
                effectId,
                nutrientValue,
                triggerValue,
                thresholdSlider.thresholdValue(),
                parseAmplifier(),
                parseDurationTicks(),
                enabledValue,
                thresholdMaxSlider.thresholdValue(),
                ambientValue,
                showParticlesValue);
    }

    private void deleteSelf() {
        host.openDeleteConfirm(listIndex, ruleIdEdit.getValue());
    }
}
