package dev.maire.nourished.core.diagnostics;

import dev.maire.nourished.config.NourishedConfig;
import dev.maire.nourished.core.Nourished;
import dev.maire.nourished.core.effect.EffectRegistry;
import dev.maire.nourished.core.nutrition.NutrientRegistry;
import dev.maire.nourished.modules.activity_driven_nutrient.core.ActivityDrivenNutrientRegistry;
import dev.marie.framework.compat.ModCompat;
import dev.marie.framework.diagnostics.api.DiagnosticProfile;
import dev.marie.framework.diagnostics.api.DiagnosticsAPI;
import dev.marie.framework.diagnostics.api.FailureCategory;
import dev.marie.framework.diagnostics.api.FailureSubmission;
import dev.marie.framework.diagnostics.api.Severity;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;

/** Hooks Nourished into MariesLib's crash diagnosis; reports land in config/nourished/crash-reports/. */
public final class NourishedDiagnostics {

    private NourishedDiagnostics() {}

    public static void register() {
        try {
            DiagnosticsAPI.register(DiagnosticProfile.builder(Nourished.MODID)
                    .packages("dev.maire.nourished")
                    .provider("registries", (ctx, section) -> {
                        section.entry("nutrients", NutrientRegistry.getAll().size());
                        section.entry("nutrientKeys", String.join(",", NutrientRegistry.getKeys()));
                        section.entry("effects", EffectRegistry.getAll().size());
                        section.entry("compatEntries", ModCompat.getAllEntries().size());
                    })
                    .provider("modules", (ctx, section) -> {
                        NourishedConfig c = NourishedConfig.get();
                        for (Map.Entry<String, ?> e : c.moduleToggles().entrySet()) {
                            section.entry(e.getKey(), c.isModuleEnabled(e.getKey()));
                        }
                        section.entry("activityModules", ActivityDrivenNutrientRegistry.enabled());
                    })
                    .build());
        } catch (RuntimeException e) {
            // never let diagnostics stop the mod from loading
            Nourished.LOGGER.warn("[Nourished] Could not register crash diagnostics", e);
        }
    }

    public static void report(Throwable failure, Consumer<FailureSubmission.Builder> details) {
        DiagnosticsAPI.reportFailure(Nourished.MODID, failure, details);
    }

    public static void report(String description, Consumer<FailureSubmission.Builder> details) {
        DiagnosticsAPI.reportFailure(Nourished.MODID, description, details);
    }

    /** A config/override JSON file failed to load, save or parse. */
    public static void configFile(String component, Object file, String action, Throwable failure) {
        report(failure, f -> f
                .component(component)
                .subsystem("config")
                .category(FailureCategory.CONFIGURATION)
                .severity(Severity.ERROR)
                .context("file", name(file))
                .context("action", action));
    }

    /** An export or report written on request (nutrient export, tag audit) failed. */
    public static void exportFile(String component, Object target, Throwable failure) {
        report(failure, f -> f
                .component(component)
                .subsystem("export")
                .category(FailureCategory.DATA_PROCESSING)
                .severity(Severity.WARNING)
                .context("target", name(target)));
    }

    // absolute paths can carry the OS user name, so keep only the file name
    private static String name(Object file) {
        if (file instanceof Path p) {
            Path name = p.isAbsolute() ? p.getFileName() : p;
            return String.valueOf(name);
        }
        return String.valueOf(file);
    }
}
