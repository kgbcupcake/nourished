package dev.maire.nourished.client.config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.Locale;

final class EffectCardRenderer {
    private EffectCardRenderer() {
    }

    static int expandedHeight(EffectCard c) {
        int h = 0;
        h += EffectBuilderWidget.EDIT_H;
        h += 16;
        h += EffectBuilderWidget.EDIT_H;
        h += 28;
        h += EffectBuilderWidget.BTN_H;
        h += 12;
        if ("between".equals(c.triggerValue)) {
            h += EffectBuilderWidget.BTN_H + 12;
        }
        h += EffectBuilderWidget.BTN_H;
        h += 18;
        h += EffectBuilderWidget.EDIT_H;
        h += 10;
        h += EffectBuilderWidget.BTN_H;
        h += 6;
        h += 10;
        h += EffectBuilderWidget.BTN_H;
        h += 6;
        h += EffectBuilderWidget.BTN_H;
        h += 4;
        return h;
    }

    static void renderExpanded(EffectCard c, GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float delta, boolean editable) {
        Minecraft mc = Minecraft.getInstance();
        c.expandToggle.setX(x);
        c.expandToggle.setY(y);
        c.expandToggle.setMessage(Component.literal("▼"));
        c.expandToggle.setWidth(20);
        c.expandToggle.active = editable;
        c.expandToggle.render(g, mouseX, mouseY, delta);

        c.ruleIdEdit.setX(x + 24);
        c.ruleIdEdit.setY(y);
        c.ruleIdEdit.setWidth(w - 24);
        c.ruleIdEdit.setHeight(EffectBuilderWidget.EDIT_H);
        c.ruleIdEdit.setEditable(editable);
        c.ruleIdEdit.render(g, mouseX, mouseY, delta);

        int lineY = y + EffectBuilderWidget.EDIT_H + 16;
        g.drawString(mc.font, Component.translatable("config.nourished.effects.mobEffect").getString(), x, lineY - 10, 0xA0A0A0, false);
        c.effectEdit.setX(x);
        c.effectEdit.setY(lineY);
        c.effectEdit.setWidth(w);
        c.effectEdit.setHeight(EffectBuilderWidget.EDIT_H);
        c.effectEdit.setEditable(editable);
        boolean effectIdValid = c.isEffectIdValid();
        c.effectEdit.setTextColor(effectIdValid ? 0xE0E0E0 : 0xFF8080);
        c.lastEffectEditX = x;
        c.lastEffectEditY = lineY;
        c.lastEffectEditW = w;
        c.effectEdit.render(g, mouseX, mouseY, delta);

        if (!effectIdValid) {
            g.drawString(mc.font, Component.translatable("config.nourished.effects.mobEffect.invalid"), x, lineY + EffectBuilderWidget.EDIT_H + 2, 0xFF8080, false);
        } else {
            g.drawString(mc.font, Component.translatable("config.nourished.effects.mobEffect.valid"), x, lineY + EffectBuilderWidget.EDIT_H + 2, 0x80FF80, false);
        }

        lineY += EffectBuilderWidget.EDIT_H + 28;
        int half = (w - EffectBuilderWidget.PAD) / 2;
        c.nutrientButton.setX(x);
        c.nutrientButton.setY(lineY);
        c.nutrientButton.setWidth(half);
        c.nutrientButton.active = editable;
        c.nutrientButton.render(g, mouseX, mouseY, delta);

        c.triggerButton.setX(x + half + EffectBuilderWidget.PAD);
        c.triggerButton.setY(lineY);
        c.triggerButton.setWidth(half);
        c.triggerButton.active = editable;
        c.triggerButton.render(g, mouseX, mouseY, delta);

        lineY += EffectBuilderWidget.BTN_H + 12;
        g.drawString(mc.font, Component.translatable("config.nourished.effects.threshold").getString(), x, lineY - 10, 0xA0A0A0, false);
        c.thresholdSlider.setX(x);
        c.thresholdSlider.setY(lineY);
        c.thresholdSlider.setWidth(w);
        c.thresholdSlider.active = editable;
        c.thresholdSlider.render(g, mouseX, mouseY, delta);

        if ("between".equals(c.triggerValue)) {
            lineY += EffectBuilderWidget.BTN_H + 12;
            g.drawString(mc.font, "Max threshold:", x, lineY - 10, 0xA0A0A0, false);
            c.thresholdMaxSlider.setX(x);
            c.thresholdMaxSlider.setY(lineY);
            c.thresholdMaxSlider.setWidth(w);
            c.thresholdMaxSlider.active = editable;
            c.thresholdMaxSlider.render(g, mouseX, mouseY, delta);
        } else {
            c.thresholdMaxSlider.setY(-2000);
        }

        lineY += EffectBuilderWidget.BTN_H + 16;
        c.amplifierEdit.setX(x);
        c.amplifierEdit.setY(lineY);
        c.amplifierEdit.setWidth(52);
        c.amplifierEdit.render(g, mouseX, mouseY, delta);

        c.durationEdit.setX(x + 60);
        c.durationEdit.setY(lineY);
        c.durationEdit.setWidth(80);
        c.durationEdit.render(g, mouseX, mouseY, delta);

        int dur = c.parseDurationTicks();
        float sec = dur / 20.0f;
        String secLabel = String.format(Locale.ROOT, " (%.2f s)", sec);
        g.drawString(mc.font, secLabel, x + 150, lineY + 5, 0xC8C8C8, false);

        lineY += EffectBuilderWidget.EDIT_H + 10;
        c.enabledButton.setX(x);
        c.enabledButton.setY(lineY);
        c.enabledButton.setWidth(w);
        c.enabledButton.active = editable;
        c.enabledButton.render(g, mouseX, mouseY, delta);

        lineY += EffectBuilderWidget.BTN_H + 10;
        c.ambientButton.setX(x);
        c.ambientButton.setY(lineY);
        c.ambientButton.setWidth(half);
        c.ambientButton.active = editable;
        c.ambientButton.render(g, mouseX, mouseY, delta);

        c.showParticlesButton.setX(x + half + EffectBuilderWidget.PAD);
        c.showParticlesButton.setY(lineY);
        c.showParticlesButton.setWidth(half);
        c.showParticlesButton.active = editable;
        c.showParticlesButton.render(g, mouseX, mouseY, delta);

        lineY += EffectBuilderWidget.BTN_H + 6;
        int actionGap = 6;
        int actionW = Math.max(60, (w - actionGap * 2) / 3);
        c.previewButton.setX(x);
        c.previewButton.setY(lineY);
        c.previewButton.setWidth(actionW);
        Level level = mc.level;
        c.previewButton.active = editable && mc.player != null && level != null;
        c.previewButton.render(g, mouseX, mouseY, delta);

        c.saveButton.setX(x + actionW + actionGap);
        c.saveButton.setY(lineY);
        c.saveButton.setWidth(actionW);
        c.saveButton.active = editable;
        c.saveButton.render(g, mouseX, mouseY, delta);

        c.deleteButton.setX(x + (actionW + actionGap) * 2);
        c.deleteButton.setY(lineY);
        c.deleteButton.setWidth(actionW);
        c.deleteButton.active = editable;
        c.deleteButton.render(g, mouseX, mouseY, delta);

        g.fill(x, y - 2, x + w, y - 1, 0xFF3A3A50);
    }
}
