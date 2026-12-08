package dev.maire.nourished.client.screen.diet.nutritionalhud;

import dev.marie.framework.ui.geometry.Bounds;
import dev.marie.framework.ui.hub.HubPanel;

import java.lang.reflect.Field;

/**
 * Where a {@link HubPanel} is about to draw this frame. {@link HubPanel#panelBounds()} only reports
 * the last frame's position, and a drag moves the window between frames, so anything drawn from it
 * before the hub renders (the box glow) trails the window while it moves.
 */
final class HubLiveBounds {

    private static final Field PANEL_BOUNDS = field("panelBounds");
    private static final Field COLLAPSED = field("collapsed");

    private HubLiveBounds() {
    }

    // TODO: drop once MariesLib exposes the live bounds itself.
    static Bounds of(HubPanel hub) {
        if (PANEL_BOUNDS != null && COLLAPSED != null) {
            try {
                if (!COLLAPSED.getBoolean(hub) && PANEL_BOUNDS.get(hub) instanceof Bounds live) {
                    return live;
                }
            } catch (IllegalAccessException ignored) {
            }
        }
        return hub.panelBounds();
    }

    private static Field field(String name) {
        try {
            Field f = HubPanel.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
