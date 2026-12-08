package dev.maire.nourished.client.config;

import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.core.Nourished;
import dev.marie.framework.runtime.SourceCollector;
import dev.marie.framework.scanner.analysis.MultiValueAnalysisPipeline;
import me.shedaniel.clothconfig2.gui.ClothConfigScreen;
import me.shedaniel.clothconfig2.gui.entries.TooltipListEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Cloth Config entry: scan unassigned foods with full heuristic classification,
 * reassign nutrients per row, and write generated datapack tags into the current singleplayer save.
 */
public final class FoodScannerWidget extends TooltipListEntry<Object> {

    private static final int PAD = 4;
    static final int ROW_H = 26;
    private static final int VISIBLE_ROWS = 9;
    static final int LIST_VIEWPORT_H = VISIBLE_ROWS * ROW_H;
    private static final int HEADER_H = 28;
    private static final int BUTTON_H = 20;
    private static final int BUTTON_ROW_H = BUTTON_H + 4;
    private static final int STATUS_ROW_H = 14;

    private final Button scanButton;
    private final Button analysisButton;
    private final Button writeButton;
    private final Button fullExportButton;
    private final List<FoodScannerRow> rows = new ArrayList<>();
    private boolean hasRunScan;
    private boolean analysisRunning;

    @Nullable
    private Component analysisStatus;

    private int scroll;
    private int lastListX;
    private int lastListY;
    private int lastListW;
    private int lastListH;

    @Nullable
    private FoodScannerRow hoveredRow;

    public FoodScannerWidget() {
        super(
                Component.translatable("config.nourished.foodScanner.title"),
                Optional::empty,
                false);
        this.scanButton = Button.builder(Component.translatable("config.nourished.foodScanner.scan"), b -> runScan())
                .bounds(0, 0, 120, BUTTON_H)
                .build();
        this.analysisButton = Button.builder(Component.translatable("config.nourished.foodScanner.runAnalysis"), b -> runAnalysis())
                .bounds(0, 0, 140, BUTTON_H)
                .build();
        this.writeButton = Button.builder(Component.translatable("config.nourished.foodScanner.writeDatapack"), b -> FoodScannerExports.writeDatapack(rows))
                .bounds(0, 0, 160, BUTTON_H)
                .build();
        this.fullExportButton = Button.builder(Component.translatable("config.nourished.foodScanner.fullExport"), b -> FoodScannerExports.fullExport())
                .bounds(0, 0, 160, BUTTON_H)
                .build();
    }

    private void runScan() {
        rows.clear();
        scroll = 0;
        hasRunScan = true;
        rows.addAll(FoodScannerRow.scanAll());
        requestReferenceRebuilding();
    }

    private void runAnalysis() {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            mc.getToasts().addToast(new FoodScannerToasts.NoWorldToast());
            return;
        }
        if (!canScan() || analysisRunning) {
            return;
        }

        analysisRunning = true;
        analysisStatus = Component.translatable("config.nourished.foodScanner.analysisStarting");
        requestReferenceRebuilding();

        server.execute(() -> {
            try {
                MultiValueAnalysisPipeline.runFullRegistry(
                        SourceCollector.collectAllClassifiedSources(server.getRecipeManager()), 0.15f, 0.35f, 0.10f);
                mc.execute(() -> finishAnalysis(mc, null));
            } catch (RuntimeException ex) {
                mc.execute(() -> finishAnalysis(mc, ex));
            }
        });
    }

    private void finishAnalysis(Minecraft mc, @Nullable RuntimeException ex) {
        analysisRunning = false;
        analysisStatus = null;
        if (ex != null) {
            Nourished.LOGGER.error("[FoodScannerWidget] Analysis failed", ex);
            NourishedDiagnostics.exportFile("FoodScannerWidget", "scanner_analysis/", ex);
            mc.getToasts().addToast(new FoodScannerToasts.AnalysisErrorToast(
                    Component.translatable("config.nourished.foodScanner.analysisFailed")));
        } else {
            Component msg = Component.translatable(
                    "config.nourished.foodScanner.analysisWritten",
                    "config/" + Nourished.MODID + "/scanner_analysis/");
            mc.getToasts().addToast(new FoodScannerToasts.WriteToast(msg));
        }
        requestReferenceRebuilding();
    }

    private boolean canScan() {
        return Minecraft.getInstance().level != null;
    }

    private boolean canWrite() {
        return Minecraft.getInstance().getSingleplayerServer() != null && !rows.isEmpty();
    }

    private boolean canFullExport() {
        return Minecraft.getInstance().getSingleplayerServer() != null;
    }

    private boolean canRunAnalysis() {
        return canScan()
                && Minecraft.getInstance().getSingleplayerServer() != null
                && !analysisRunning;
    }

    @Override
    public Object getValue() {
        return Boolean.FALSE;
    }

    @Override
    public Optional<Object> getDefaultValue() {
        return Optional.empty();
    }

    @Override
    public boolean isEdited() {
        return false;
    }

    @Override
    public void save() {
    }

    @Override
    public int getItemHeight() {
        int h = HEADER_H + PAD + BUTTON_ROW_H + BUTTON_ROW_H;
        if (analysisStatus != null || analysisRunning) {
            h += STATUS_ROW_H;
        }
        if (!rows.isEmpty()) {
            h += LIST_VIEWPORT_H + PAD + 24;
        } else if (!canScan()) {
            h += STATUS_ROW_H;
        } else if (hasRunScan) {
            h += STATUS_ROW_H + 2;
        }
        if (rows.isEmpty()) {
            h += BUTTON_ROW_H;
        }
        return h;
    }

    @Override
    public List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() {
        List<net.minecraft.client.gui.components.events.GuiEventListener> out = new ArrayList<>();
        out.add(scanButton);
        out.add(analysisButton);
        out.add(writeButton);
        out.add(fullExportButton);
        for (FoodScannerRow row : rows) {
            out.add(row.editButton);
            out.add(row.nutrientButton);
        }
        return out;
    }

    @Override
    public List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables() {
        List<net.minecraft.client.gui.narration.NarratableEntry> out = new ArrayList<>();
        out.add(scanButton);
        out.add(analysisButton);
        out.add(writeButton);
        out.add(fullExportButton);
        for (FoodScannerRow row : rows) {
            out.add(row.editButton);
            out.add(row.nutrientButton);
        }
        return out;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (rows.isEmpty()) {
            return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
        }
        if (mouseX >= lastListX && mouseX < lastListX + lastListW
                && mouseY >= lastListY && mouseY < lastListY + lastListH) {
            int maxScroll = Math.max(0, rows.size() * ROW_H - LIST_VIEWPORT_H);
            scroll = Mth.clamp(scroll - (int) (deltaY * ROW_H), 0, maxScroll);
            requestReferenceRebuilding();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    @Override
    public void render(
            GuiGraphics graphics,
            int index,
            int y,
            int x,
            int entryWidth,
            int entryHeight,
            int mouseX,
            int mouseY,
            boolean isHovered,
            float delta) {
        if (!canScan() && !rows.isEmpty()) {
            rows.clear();
            hasRunScan = false;
            scroll = 0;
        }
        if (!isRowVisible(y, getItemHeight())) {
            scanButton.setY(-2000);
            analysisButton.setY(-2000);
            writeButton.setY(-2000);
            fullExportButton.setY(-2000);
            for (FoodScannerRow row : rows) {
                row.nutrientButton.setY(-2000);
            }
            return;
        }
        super.render(graphics, index, y, x, entryWidth, entryHeight, mouseX, mouseY, isHovered, delta);

        Minecraft mc = Minecraft.getInstance();
        int innerW = entryWidth - 8;
        int sx = x + 4;
        int cy = y + 16;

        scanButton.setWidth(Math.min(120, innerW));
        scanButton.setX(sx + innerW - scanButton.getWidth());
        scanButton.setY(cy);
        scanButton.setHeight(BUTTON_H);
        scanButton.active = isEditable() && canScan();
        scanButton.render(graphics, mouseX, mouseY, delta);
        cy += BUTTON_ROW_H;

        analysisButton.setWidth(Math.min(140, innerW));
        analysisButton.setX(sx + innerW - analysisButton.getWidth());
        analysisButton.setY(cy);
        analysisButton.setHeight(BUTTON_H);
        analysisButton.active = isEditable() && canRunAnalysis();
        analysisButton.render(graphics, mouseX, mouseY, delta);
        cy += BUTTON_ROW_H;

        if (analysisStatus != null) {
            graphics.drawString(mc.font, analysisStatus, sx, cy, 0xA0A0A0, false);
            cy += STATUS_ROW_H;
        }

        if (rows.isEmpty()) {
            Component hint = !canScan()
                    ? Component.translatable("config.nourished.foodScanner.noWorld")
                    : (hasRunScan ? Component.translatable("config.nourished.foodScanner.noResults") : null);
            if (hint != null) {
                graphics.drawString(mc.font, hint, sx, cy, 0xA0A0A0, false);
                cy += STATUS_ROW_H;
            }
            fullExportButton.setX(sx);
            fullExportButton.setY(cy);
            fullExportButton.setWidth(Math.min(160, innerW));
            fullExportButton.setHeight(BUTTON_H);
            fullExportButton.active = isEditable() && canFullExport();
            fullExportButton.render(graphics, mouseX, mouseY, delta);
            writeButton.active = false;
            writeButton.setY(-2000);
            return;
        }

        lastListX = sx;
        lastListY = cy;
        lastListW = innerW;
        lastListH = LIST_VIEWPORT_H;

        hoveredRow = FoodScannerListRenderer.renderRows(
                graphics, mc.font, rows, sx, cy, innerW, scroll, mouseX, mouseY, delta, isEditable());

        cy += LIST_VIEWPORT_H + PAD;
        int bottomBtnW = Math.min(160, Math.max(80, (innerW - 4) / 2));
        writeButton.setX(sx);
        writeButton.setY(cy);
        writeButton.setWidth(bottomBtnW);
        writeButton.setHeight(BUTTON_H);
        writeButton.active = isEditable() && canWrite();
        writeButton.render(graphics, mouseX, mouseY, delta);

        fullExportButton.setX(sx + bottomBtnW + 4);
        fullExportButton.setY(cy);
        fullExportButton.setWidth(bottomBtnW);
        fullExportButton.setHeight(BUTTON_H);
        fullExportButton.active = isEditable() && canFullExport();
        fullExportButton.render(graphics, mouseX, mouseY, delta);

        if (hoveredRow != null && !hoveredRow.topSignals.isEmpty()) {
            FoodScannerListRenderer.renderSignalTooltip(graphics, mc.font, hoveredRow, mouseX, mouseY);
        }
    }

    private boolean isRowVisible(int y, int h) {
        if (!(Minecraft.getInstance().screen instanceof ClothConfigScreen cloth) || cloth.listWidget == null) {
            return true;
        }
        return y < cloth.listWidget.bottom && y + h > cloth.listWidget.top;
    }
}
