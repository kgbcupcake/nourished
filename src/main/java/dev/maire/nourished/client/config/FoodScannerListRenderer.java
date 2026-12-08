package dev.maire.nourished.client.config;

import dev.marie.framework.scanner.ClassificationSignal;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Draws the scrollable result list and the per-row signal tooltip for the food scanner. */
final class FoodScannerListRenderer {

    private static final int COLOR_CONFIDENT = 0xFF90EE90;
    private static final int COLOR_UNCERTAIN = 0xFFFFD700;

    private FoodScannerListRenderer() {
    }

    /** Renders the rows inside the list viewport and returns the hovered row, if any. */
    @Nullable
    static FoodScannerRow renderRows(
            GuiGraphics graphics,
            Font font,
            List<FoodScannerRow> rows,
            int sx,
            int cy,
            int innerW,
            int scroll,
            int mouseX,
            int mouseY,
            float delta,
            boolean editable) {
        int rowH = FoodScannerWidget.ROW_H;
        int viewportH = FoodScannerWidget.LIST_VIEWPORT_H;

        graphics.fill(sx, cy, sx + innerW, cy + viewportH, 0x66000000);
        graphics.renderOutline(sx, cy, innerW, viewportH, 0xFF404040);

        int clipTop = cy;
        int clipBottom = cy + viewportH;
        graphics.enableScissor(sx, clipTop, sx + innerW, clipBottom);

        FoodScannerRow hovered = null;
        int y0 = cy - scroll;
        for (int i = 0; i < rows.size(); i++) {
            FoodScannerRow row = rows.get(i);
            int ry = y0 + i * rowH;
            if (ry + rowH < clipTop || ry > clipBottom) {
                row.nutrientButton.setY(-2000);
                continue;
            }

            boolean rowHovered = mouseX >= sx && mouseX < sx + innerW && mouseY >= ry && mouseY < ry + rowH;
            if (rowHovered) {
                hovered = row;
                graphics.fill(sx, ry, sx + innerW, ry + rowH, 0x33FFFFFF);
            }

            int textColor = row.uncertain ? COLOR_UNCERTAIN : COLOR_CONFIDENT;

            String idStr = row.itemId.toString();
            int btnW = Math.min(110, Math.max(72, innerW / 3));
            int editBtnW = 18;
            int idMaxW = Math.max(24, innerW - btnW - editBtnW - 16);
            idStr = NourishedConfigSharedWidgets.ellipsize(font, idStr, idMaxW);
            graphics.drawString(font, idStr, sx + 4, ry + 4, textColor, false);

            String spreadStr = String.format("%.1f", row.confidenceSpread);
            String confidenceLabel = row.uncertain ? "?" : "✓";
            graphics.drawString(font, confidenceLabel + " " + spreadStr, sx + 4, ry + 14, 0xAAAAAA, false);

            row.editButton.setX(sx + innerW - btnW - editBtnW - 8);
            row.editButton.setY(ry + 4);
            row.editButton.setWidth(editBtnW);
            row.editButton.active = editable;
            row.editButton.render(graphics, mouseX, mouseY, delta);

            row.nutrientButton.setX(sx + innerW - btnW - 4);
            row.nutrientButton.setY(ry + 4);
            row.nutrientButton.setWidth(btnW);
            row.nutrientButton.active = editable;
            row.nutrientButton.render(graphics, mouseX, mouseY, delta);
        }

        graphics.disableScissor();
        return hovered;
    }

    static void renderSignalTooltip(GuiGraphics graphics, Font font, FoodScannerRow row, int mouseX, int mouseY) {
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.literal(row.itemId.toString()).withStyle(s -> s.withBold(true)));
        tooltip.add(Component.literal(""));
        tooltip.add(Component.literal("Classification: " + row.assignedNutrient));
        tooltip.add(Component.literal("Confidence Spread: " + String.format("%.2f", row.confidenceSpread)));
        tooltip.add(Component.literal(row.uncertain ? "Status: Uncertain (needs review)" : "Status: Confident"));
        tooltip.add(Component.literal(""));
        tooltip.add(Component.literal("Top Signals:").withStyle(s -> s.withUnderlined(true)));
        for (ClassificationSignal sig : row.topSignals) {
            tooltip.add(Component.literal("  " + sig.signalType() + ": " + sig.source()));
        }

        graphics.renderTooltip(font, tooltip, Optional.empty(), mouseX, mouseY);
    }
}
