package dev.maire.nourished.client.config;

import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.nutrition.NutrientRegistry;
import dev.marie.framework.scanner.ClassificationResult;
import dev.marie.framework.scanner.ClassificationSignal;
import dev.marie.framework.scanner.ItemScanner;
import dev.marie.framework.ui.itemeditor.ItemEditorApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.ArrayList;
import java.util.List;

/** One scanned food in the scanner list, with its cycling nutrient assignment. */
final class FoodScannerRow {
    final ResourceLocation itemId;
    final String fallbackValue;
    final boolean uncertain;
    final float confidenceSpread;
    final List<ClassificationSignal> topSignals;
    private final List<String> keys;
    String assignedNutrient;
    final Button nutrientButton;
    final Button editButton;

    FoodScannerRow(ResourceLocation itemId,
                   String fallbackValue,
                   String dominant,
                   boolean uncertain,
                   float confidenceSpread,
                   List<ClassificationSignal> topSignals,
                   List<String> keys,
                   Runnable onEdit) {
        this.itemId = itemId;
        this.fallbackValue = fallbackValue;
        this.uncertain = uncertain;
        this.confidenceSpread = confidenceSpread;
        this.topSignals = topSignals;
        this.keys = keys;
        this.assignedNutrient = dominant;
        this.nutrientButton = Button.builder(Component.literal(assignedNutrient), b -> cycle())
                .bounds(0, 0, 100, 18)
                .build();
        this.editButton = Button.builder(Component.literal("✎"), b -> onEdit.run())
                .bounds(0, 0, 18, 18)
                .tooltip(Tooltip.create(Component.translatable("config.nourished.foodScanner.editItem")))
                .build();
    }

    static List<FoodScannerRow> scanAll() {
        List<FoodScannerRow> out = new ArrayList<>();
        List<String> keys = NutrientRegistry.getKeys();

        for (ItemScanner.ScanHit hit : ItemScanner.scan()) {
            ClassificationResult result = hit.result();
            String dominant = result != null ? result.dominant() : hit.fallbackValue();
            boolean uncertain = result != null && result.uncertain();
            float spread = result != null ? result.confidenceSpread() : 0f;
            List<ClassificationSignal> signals = result != null ? result.topSignals(3) : List.of();

            ResourceLocation itemId = hit.itemId();
            out.add(new FoodScannerRow(itemId, hit.fallbackValue(), dominant, uncertain, spread, signals, keys,
                    () -> openItemEditor(itemId)));
        }
        return out;
    }

    /** Opens MarieLib's generic item value editor for a scanned row, so a value can be inspected/overridden without leaving this screen. */
    private static void openItemEditor(ResourceLocation itemId) {
        Minecraft mc = Minecraft.getInstance();
        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == null) {
            return;
        }
        RecipeManager recipeManager = mc.level != null ? mc.level.getRecipeManager() : null;
        ItemEditorApi.open(mc.screen, Nourished.MODID, new ItemStack(item), recipeManager);
    }

    private void cycle() {
        int idx = Math.max(0, keys.indexOf(assignedNutrient));
        assignedNutrient = keys.get((idx + 1) % keys.size());
        nutrientButton.setMessage(Component.literal(assignedNutrient));
    }
}
