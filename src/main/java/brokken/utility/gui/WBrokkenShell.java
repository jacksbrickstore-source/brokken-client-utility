/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.gui;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.gui.tabs.builtin.ModulesTab;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorWidget;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.Color;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLMouse;

import java.util.Locale;
import java.util.function.BooleanSupplier;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;

/** The Brokken window: logo and pages on the left, a heading and scrolling content on the right. */
public final class WBrokkenShell extends WContainer implements MeteorWidget {
    private static final double WIDTH = 1080, HEIGHT = 720, SIDEBAR = 202, LOGO = 76, HEADER = 100, EDGE = 18;
    private static final double HEADING_SIZE = 1.9, SUBTITLE_SIZE = 0.88;

    private final Tab tab;
    private final @Nullable String page;
    private final String title;
    private final String subtitle;

    private WView sidebar;
    private WView content;
    private WHorizontalList actions;

    public WBrokkenShell(Tab tab, @Nullable String page, String title, String subtitle) {
        this.tab = tab;
        this.page = page;
        this.title = title;
        this.subtitle = subtitle;
    }

    /** What each client page is for. */
    public static String describe(Tab tab) {
        return switch (tab.name) {
            case "HUD" -> "What shows on your screen while you play.";
            case "Friends" -> "Modules leave these players alone.";
            case "Macros" -> "Keys that send a message or a command.";
            case "Profiles" -> "Save a whole setup and switch between them.";
            case "Config" -> "General options for the client.";
            case "About" -> "Version, source code and credits.";
            case "GUI" -> "Colors and size of this menu.";
            default -> "";
        };
    }

    public WView content() {
        return content;
    }

    public WHorizontalList actions() {
        return actions;
    }

    /** Room for content, not counting the scroll bar. */
    public double contentWidth() {
        return width - theme.scale(SIDEBAR + EDGE * 2) - theme.scale(12);
    }

    // Building

    @Override
    public void init() {
        sidebar = add(theme.view()).widget();
        sidebar.hasScrollBar = false;
        sidebar.spacing = 1;

        sidebar.add(new WHeading("Modules")).expandX();
        modulePage("all", "All modules", () -> false);
        modulePage("favorites", "Favorites", () -> false);
        for (Category category : Modules.loopCategories()) {
            modulePage(BrokkenModulesScreen.pageOf(category), category.name, () -> anyActive(category));
        }

        sidebar.add(new WHeading("Client")).expandX().padTop(8);
        for (Tab other : Tabs.get()) {
            if (other instanceof ModulesTab) continue;
            sidebar.add(new WNavItem(iconOf(other), other.name, other == tab, () -> false, () -> keepMouse(() -> other.openScreen(theme)))).expandX();
        }

        actions = add(theme.horizontalList()).widget();
        content = add(theme.view()).widget();
        content.spacing = 6;
        content.scrollOnlyWhenMouseOver = true;
    }

    private void modulePage(String id, String name, BooleanSupplier dot) {
        sidebar.add(new WNavItem(id, name, id.equals(page), dot, () -> {
            if (mc.gui.screen() instanceof BrokkenModulesScreen screen) screen.show(id);
            else keepMouse(() -> mc.gui.setScreen(new BrokkenModulesScreen(theme, id)));
        })).expandX();
    }

    private static boolean anyActive(Category category) {
        for (Module module : Modules.get().getGroup(category)) {
            if (module.isActive()) return true;
        }
        return false;
    }

    private static String iconOf(Tab tab) {
        String name = tab.name.toLowerCase(Locale.ROOT);
        return switch (name) {
            case "hud", "friends", "macros", "profiles", "config", "gui", "about" -> name;
            default -> "path";
        };
    }

    /** Minecraft moves the cursor to the middle when the screen changes. Put it back. */
    static void keepMouse(Runnable change) {
        var window = mc.getWindow();
        double x = mc.mouseHandler.getScaledXPos(window) * window.getScreenWidth() / window.getGuiScaledWidth();
        double y = mc.mouseHandler.getScaledYPos(window) * window.getScreenHeight() / window.getGuiScaledHeight();
        change.run();
        SDLMouse.SDL_WarpMouseInWindow(window.handle(), (float) x, (float) y);
    }

    // Layout

    @Override
    public void calculateSize() {
        width = Math.round(Math.min(theme.scale(WIDTH), getWindowWidth() - theme.scale(32)));
        height = Math.round(Math.min(theme.scale(HEIGHT), getWindowHeight() - theme.scale(32)));

        sidebar.maxHeight = height - theme.scale(LOGO + 12);
        sidebar.minWidth = SIDEBAR - 20;
        content.maxHeight = height - theme.scale(HEADER + EDGE);
        content.minWidth = (width - theme.scale(SIDEBAR + EDGE * 2)) / theme.scale(1);

        for (Cell<?> cell : cells) cell.widget().calculateSize();
    }

    @Override
    protected void onCalculateWidgetPositions() {
        sidebar.x = x + theme.scale(10);
        sidebar.y = y + theme.scale(LOGO);

        content.x = x + theme.scale(SIDEBAR + EDGE);
        content.y = y + theme.scale(HEADER);

        actions.x = x + width - theme.scale(EDGE) - actions.width;
        actions.y = y + theme.scale(32);
    }

    // Drawing

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        MeteorGuiTheme theme = theme();

        // A soft rim, the page, and the line beside the pages
        double rim = theme.scale(6);
        renderer.rounded(x - rim, y - rim, width + rim * 2, height + rim * 2, theme.scale(24), RIM);
        renderer.roundedBox(x, y, width, height, theme.scale(18), theme.outlineColor.get(), theme.pageColor.get());
        renderer.quad(x + theme.scale(SIDEBAR), y + 1, Math.max(1, theme.scale(1)), height - 2, theme.outlineColor.get());

        // Logo
        double logo = theme.scale(36);
        double logoX = x + theme.scale(20), logoY = y + theme.scale(20);
        renderer.rounded(logoX, logoY, logo, logo, theme.scale(10), theme.accentColor.get());
        double letter = theme.textWidth("B") * 1.25;
        renderer.text("B", logoX + (logo - letter) / 2, logoY + (logo - theme.textHeight() * 1.25) / 2, theme.titleTextColor.get(), 1.25);
        renderer.text("Brokken", logoX + logo + theme.scale(11), logoY + theme.scale(1), light(theme), 0.92);
        renderer.text("Utility " + MeteorClient.VERSION, logoX + logo + theme.scale(11), logoY + theme.scale(18), theme.textSecondaryColor(), 0.8);

        // Heading
        double left = x + theme.scale(SIDEBAR + EDGE);
        renderer.text(title, left, y + theme.scale(18), theme.titleTextColor.get(), HEADING_SIZE);
        renderer.text(subtitle, left, y + theme.scale(62), theme.textSecondaryColor(), SUBTITLE_SIZE);
    }

    private static final Color RIM = new Color(255, 255, 255, 18);

    /** The accent color, lightened for text on dark. */
    static Color light(MeteorGuiTheme theme) {
        return mix(theme.accentColor.get(), Color.WHITE, 0.45);
    }

    static Color mix(Color a, Color b, double amount) {
        return new Color(
            (int) (a.r + (b.r - a.r) * amount),
            (int) (a.g + (b.g - a.g) * amount),
            (int) (a.b + (b.b - a.b) * amount)
        );
    }

    /** A small label above a group of pages. */
    private static final class WHeading extends meteordevelopment.meteorclient.gui.widgets.WWidget implements MeteorWidget {
        private final String text;

        private WHeading(String text) {
            this.text = text;
        }

        @Override
        protected void onCalculateSize() {
            height = theme.scale(24);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            renderer.text(text, x + theme.scale(12), y + theme.scale(3), theme.textSecondaryColor(), 0.86);
        }
    }

    private static final class WNavItem extends WPressable implements MeteorWidget {
        private final String icon, name;
        private final boolean selected;
        private final BooleanSupplier dot;

        private WNavItem(String icon, String name, boolean selected, BooleanSupplier dot, Runnable action) {
            this.icon = icon;
            this.name = name;
            this.selected = selected;
            this.dot = dot;
            this.action = action;
        }

        @Override
        protected void onCalculateSize() {
            height = theme.scale(30);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            MeteorGuiTheme theme = theme();
            Color page = theme.pageColor.get(), accent = theme.accentColor.get();

            if (selected) renderer.roundedBox(x, y, width, height, theme.scale(9), mix(page, accent, 0.25), mix(page, accent, 0.11));
            else if (mouseOver) renderer.rounded(x, y, width, height, theme.scale(9), theme.backgroundColor.get());

            Color color = selected ? light(theme) : mouseOver ? theme.textColor() : mix(theme.textSecondaryColor(), theme.textColor(), 0.35);
            double size = theme.scale(19);
            renderer.navIcon(icon, x + theme.scale(12), y + (height - size) / 2, size, color);
            renderer.text(name, x + theme.scale(42), y + (height - theme.textHeight() * 0.92) / 2, color, 0.92);

            if (dot.getAsBoolean()) {
                double d = theme.scale(6);
                renderer.rounded(x + width - theme.scale(12) - d, y + (height - d) / 2, d, d, d / 2, accent);
            }
        }
    }
}
