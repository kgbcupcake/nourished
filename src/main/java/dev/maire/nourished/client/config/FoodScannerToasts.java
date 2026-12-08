package dev.maire.nourished.client.config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;

/** Toasts shown by the food scanner widget. */
final class FoodScannerToasts {

    private FoodScannerToasts() {
    }

    static final class NoWorldToast implements Toast {
        private static final long DISPLAY_MS = 4000L;
        private final Component line = Component.translatable("config.nourished.foodScanner.noWorld");

        @Override
        public int width() {
            return Math.min(360, Math.max(200, Minecraft.getInstance().font.width(line) + 24));
        }

        @Override
        public int height() {
            return 32;
        }

        @Override
        public Visibility render(GuiGraphics guiGraphics, ToastComponent toastComponent, long timeSinceLastVisible) {
            var font = toastComponent.getMinecraft().font;
            guiGraphics.fill(0, 0, width(), height(), 0xF0100010);
            guiGraphics.renderOutline(0, 0, width(), height(), 0xFF505078);
            guiGraphics.drawString(font, line, 8, 12, 0xFFFFFF, false);
            return timeSinceLastVisible >= DISPLAY_MS ? Visibility.HIDE : Visibility.SHOW;
        }
    }

    static final class AnalysisErrorToast implements Toast {
        private static final long DISPLAY_MS = 5000L;
        private final Component line;

        AnalysisErrorToast(Component line) {
            this.line = line;
        }

        @Override
        public int width() {
            return Math.min(360, Math.max(200, Minecraft.getInstance().font.width(line) + 24));
        }

        @Override
        public int height() {
            return 32;
        }

        @Override
        public Visibility render(GuiGraphics guiGraphics, ToastComponent toastComponent, long timeSinceLastVisible) {
            var font = toastComponent.getMinecraft().font;
            guiGraphics.fill(0, 0, width(), height(), 0xF0100010);
            guiGraphics.renderOutline(0, 0, width(), height(), 0xFF784040);
            guiGraphics.drawString(font, line, 8, 12, 0xFFAAAA, false);
            return timeSinceLastVisible >= DISPLAY_MS ? Visibility.HIDE : Visibility.SHOW;
        }
    }

    static final class WriteToast implements Toast {
        private static final long DISPLAY_MS = 5000L;
        private final Component line;

        WriteToast(Component line) {
            this.line = line;
        }

        @Override
        public int width() {
            return Math.min(360, Math.max(200, Minecraft.getInstance().font.width(line) + 24));
        }

        @Override
        public int height() {
            return 32;
        }

        @Override
        public Visibility render(GuiGraphics guiGraphics, ToastComponent toastComponent, long timeSinceLastVisible) {
            var font = toastComponent.getMinecraft().font;
            guiGraphics.fill(0, 0, width(), height(), 0xF0100010);
            guiGraphics.renderOutline(0, 0, width(), height(), 0xFF505078);
            guiGraphics.drawString(font, line, 8, 12, 0xFFFFFF, false);
            return timeSinceLastVisible >= DISPLAY_MS ? Visibility.HIDE : Visibility.SHOW;
        }
    }
}
