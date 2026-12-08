package dev.maire.nourished.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.diagnostics.NourishedDiagnostics;
import dev.maire.nourished.core.nutrition.NutrientFullExporter;
import dev.maire.nourished.core.nutrition.NutrientRegistry;
import dev.marie.framework.util.MarieValidation;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** File output for the food scanner: the generated nutrient-tag datapack and the full nutrient export. */
final class FoodScannerExports {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private FoodScannerExports() {
    }

    static void fullExport() {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            mc.getToasts().addToast(new FoodScannerToasts.NoWorldToast());
            return;
        }

        NutrientFullExporter.Result result = NutrientFullExporter.run();
        if (result.success()) {
            Component msg = Component.translatable(
                    "config.nourished.foodScanner.fullExportWritten",
                    "config/" + Nourished.MODID + "/nourished_nutrients_export/");
            mc.getToasts().addToast(new FoodScannerToasts.WriteToast(msg));
        } else {
            mc.getToasts().addToast(new FoodScannerToasts.AnalysisErrorToast(
                    Component.translatable("config.nourished.foodScanner.fullExportFailed")));
        }
    }

    static void writeDatapack(List<FoodScannerRow> rows) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            mc.getToasts().addToast(new FoodScannerToasts.NoWorldToast());
            return;
        }
        if (rows.isEmpty()) {
            return;
        }

        Map<String, List<String>> byNutrient = new LinkedHashMap<>();
        for (String k : NutrientRegistry.getKeys()) {
            byNutrient.put(k, new ArrayList<>());
        }
        for (FoodScannerRow row : rows) {
            List<String> list = byNutrient.get(row.assignedNutrient);
            if (list != null) {
                list.add(row.itemId.toString());
            }
        }

        Path packRoot = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("nourished-generated");
        Path tagsDir = packRoot.resolve("data").resolve(Nourished.MODID).resolve("tags").resolve("item").resolve("nutrients");
        String outputPath = packRoot.toAbsolutePath().toString();

        try {
            MarieValidation.assertPathUnder(
                    packRoot.normalize(),
                    server.getWorldPath(LevelResource.ROOT).normalize(),
                    "writeDatapack");
            int writtenCount = 0;
            Path packMetaPath = packRoot.resolve("pack.mcmeta");
            Files.createDirectories(packMetaPath.getParent());
            writePackMeta(packMetaPath);
            writtenCount++;

            Files.createDirectories(tagsDir);
            cleanRetiredTagFiles(tagsDir, byNutrient.keySet());

            for (Map.Entry<String, List<String>> e : byNutrient.entrySet()) {
                if (e.getValue().isEmpty()) {
                    continue;
                }
                Path tagFile = tagsDir.resolve(e.getKey() + ".json");
                writeTagFile(tagFile, e.getValue());
                writtenCount++;
            }

            Nourished.LOGGER.info("[Nourished] Dumped {} files to {}", writtenCount, outputPath);
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("[Nourished] Dumped " + writtenCount + " files to " + outputPath)
                        .withStyle(ChatFormatting.GREEN), false);
            }
        } catch (IOException ex) {
            Nourished.LOGGER.error("[Nourished] Dump failed while writing scanner datapack output", ex);
            NourishedDiagnostics.exportFile("FoodScannerWidget", "scanner datapack dump", ex);
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.literal("[Nourished] Dump failed: " + ex.getMessage()).withStyle(ChatFormatting.RED),
                        false
                );
            }
            return;
        }

        String toastPath = packRoot.toAbsolutePath().toString();
        Component msg = Component.translatable("config.nourished.foodScanner.wroteToast", toastPath);
        mc.getToasts().addToast(new FoodScannerToasts.WriteToast(msg));
    }

    private static void writePackMeta(Path path) throws IOException {
        JsonObject root = new JsonObject();
        JsonObject pack = new JsonObject();
        pack.addProperty("pack_format", 48);
        pack.addProperty("description", "Nourished auto-generated nutrient tags");
        root.add("pack", pack);
        try (Writer w = Files.newBufferedWriter(path)) {
            GSON.toJson(root, w);
        }
    }

    private static void cleanRetiredTagFiles(Path tagsDir, Set<String> activeNutrients) throws IOException {
        if (!Files.isDirectory(tagsDir)) {
            return;
        }

        Set<String> activeFiles = new HashSet<>();
        for (String nutrient : activeNutrients) {
            activeFiles.add(nutrient + ".json");
        }

        try (var stream = Files.list(tagsDir)) {
            for (Path path : stream.toList()) {
                if (Files.isRegularFile(path)
                        && path.getFileName().toString().endsWith(".json")
                        && !activeFiles.contains(path.getFileName().toString())) {
                    Nourished.LOGGER.info("[NourishedScanner] Removed stale generated tag: {}", path.getFileName());
                    Files.delete(path);
                }
            }
        }
    }

    private static void writeTagFile(Path path, List<String> itemIds) throws IOException {
        JsonObject obj = new JsonObject();
        obj.addProperty("replace", false);
        JsonArray values = new JsonArray();
        for (String id : itemIds) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", id);
            entry.addProperty("required", false);
            values.add(entry);
        }
        obj.add("values", values);
        try (Writer w = Files.newBufferedWriter(path)) {
            GSON.toJson(obj, w);
        }
    }
}
