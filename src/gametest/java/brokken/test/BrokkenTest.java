/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.test;

import brokken.utility.CrashGuard;
import brokken.utility.Twins;
import brokken.utility.WurstModule;
import brokken.utility.gui.BrokkenModulesScreen;
import brokken.utility.rust.RustModule;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.Settings;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.wurstclient.Feature;
import net.wurstclient.WurstClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Starts the real game, opens every page of the menu and switches every module on and off. */
public class BrokkenTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("BrokkenTest");

    /** These leave the world, talk to other programs or need a second player. */
    private static final Set<String> SKIP = Set.of("auto-log", "auto-leave", "panic", "swarm", "discord-presence");

    private final List<String> problems = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        LOG.info("STEP title screen reached");
        context.takeScreenshot("title");
        clicks(context, "title screen");

        TestWorldSave save;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            world.getConnection().waitForChunksRender();
            LOG.info("STEP world loaded");

            menu(context);
            clicks(context, "world");
            sizes(context);
            brokenScreen(context);
            settings(context);
            modules(context);
            twins(context);
            rust(context);
            names(context);
        }
        reopen(context, save);

        for (String caught : CrashGuard.CAUGHT) problems.add("Caught: " + caught);

        LOG.info("RESULT {} problems", problems.size());
        for (String problem : problems) LOG.error("PROBLEM {}", problem);
        if (!problems.isEmpty()) throw new AssertionError(problems.size() + " problems, see the log");
    }

    private void menu(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_RSHIFT);
        context.waitTicks(5);
        boolean open = context.computeOnClient(mc -> mc.gui.screen() instanceof BrokkenModulesScreen);
        if (!open) problems.add("Right Shift did not open the menu");
        context.takeScreenshot("menu_all");

        List<String> pages = new ArrayList<>(List.of("favorites"));
        for (Category category : Modules.loopCategories()) pages.add(category.name.toLowerCase(Locale.ROOT));
        for (String page : pages) {
            LOG.info("TRY page {}", page);
            context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
            context.waitTicks(4);
            context.takeScreenshot("menu_" + page);
        }
        for (Tab tab : Tabs.get()) {
            LOG.info("TRY tab {}", tab.name);
            context.runOnClient(mc -> tab.openScreen(GuiThemes.get()));
            context.waitTicks(4);
            context.takeScreenshot("tab_" + tab.name.toLowerCase(Locale.ROOT));
        }
        context.runOnClient(mc -> mc.gui.setScreen(null));
        context.waitTicks(3);
        LOG.info("STEP menu pages done");
    }

    /** The menu grows with the window, so every page has to work at the sizes people really have. */
    private void sizes(ClientGameTestContext context) {
        int[] normal = context.computeOnClient(mc -> new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
        // A MacBook, 1080p, 1440p, 4K and two in-between windows
        int[][] sizes = {{2560, 1598}, {1920, 1080}, {2560, 1440}, {3840, 2160}, {1700, 1351}, {1500, 1890}};
        for (int[] size : sizes) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.waitTicks(3);
            int real = context.computeOnClient(mc -> mc.getWindow().getHeight());
            rounded = 0;

            List<String> pages = new ArrayList<>(List.of("all", "favorites"));
            for (Category category : Modules.loopCategories()) pages.add(category.name.toLowerCase(Locale.ROOT));
            for (String page : pages) open(context, size, page, mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
            for (Tab tab : Tabs.get()) open(context, size, tab.name, mc -> tab.openScreen(GuiThemes.get()));
            for (Module module : all()) open(context, size, module.name, mc -> mc.gui.setScreen(GuiThemes.get().moduleScreen(module)));

            context.runOnClient(mc -> mc.gui.setScreen(null));
            LOG.info("STEP window {}x{} (really {} high) done, {} screens had the rounding that used to crash", size[0], size[1], real, rounded);
        }
        context.getInput().resizeWindow(normal[0], normal[1]);
        context.waitTicks(3);
    }

    private int rounded;

    private void open(ClientGameTestContext context, int[] size, String what, Action action) {
        LOG.info("TRY {}x{} {}", size[0], size[1], what);
        attempt(context, size[0] + "x" + size[1] + " " + what, action);
        context.waitTicks(1);
        rounded += context.computeOnClient(mc -> {
            if (!(mc.gui.screen() instanceof WidgetScreen screen)) return 0;
            try {
                java.lang.reflect.Field root = WidgetScreen.class.getDeclaredField("root");
                root.setAccessible(true);
                return tooTall((WWidget) root.get(screen)) ? 1 : 0;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static boolean tooTall(WWidget widget) throws ReflectiveOperationException {
        if (widget instanceof WView) {
            java.lang.reflect.Field inside = WView.class.getDeclaredField("actualHeight");
            inside.setAccessible(true);
            if (inside.getDouble(widget) < widget.height) return true;
        }
        if (widget instanceof WContainer container) {
            for (var cell : container.cells) if (tooTall(cell.widget())) return true;
        }
        return false;
    }

    /** A screen that fails while drawing must close, and the menu has to work afterwards. */
    private void brokenScreen(ClientGameTestContext context) {
        int before = CrashGuard.CAUGHT.size();
        context.runOnClient(mc -> mc.gui.setScreen(new WidgetScreen(GuiThemes.get(), "Broken on purpose") {
            @Override
            public void initWidgets() {
                add(new WWidget() {
                    @Override
                    protected void onCalculateSize() {
                        width = height = 50;
                    }

                    @Override
                    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
                        throw new IllegalStateException("broken on purpose");
                    }
                });
            }
        }));
        context.waitTicks(5);
        boolean closed = context.computeOnClient(mc -> mc.gui.screen() == null);
        if (!closed || CrashGuard.CAUGHT.size() != before + 1) problems.add("A broken screen did not close cleanly: " + CrashGuard.CAUGHT);
        while (CrashGuard.CAUGHT.size() > before) CrashGuard.CAUGHT.removeLast();

        context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), "all")));
        context.waitTicks(5);
        if (!context.computeOnClient(mc -> mc.gui.screen() instanceof BrokkenModulesScreen)) problems.add("The menu did not open after a broken screen");
        context.takeScreenshot("menu_after_broken");
        context.runOnClient(mc -> mc.gui.setScreen(null));
        LOG.info("STEP broken screen closed: {}", closed);
    }

    private static List<Module> all() {
        List<Module> modules = new ArrayList<>(Modules.get().getAll());
        modules.sort(Comparator.comparing(module -> module.name));
        return modules;
    }

    private void settings(ClientGameTestContext context) {
        for (Module module : all()) {
            LOG.info("TRY settings {}", module.name);
            attempt(context, module.name + " settings", mc -> mc.gui.setScreen(GuiThemes.get().moduleScreen(module)));
            context.waitTicks(1);
        }
        context.takeScreenshot("settings_last");
        context.runOnClient(mc -> mc.gui.setScreen(null));
        LOG.info("STEP settings screens done");
    }

    private void modules(ClientGameTestContext context) {
        int count = 0;
        for (Module module : all()) {
            if (SKIP.contains(module.name)) continue;
            LOG.info("TRY module {}", module.name);

            boolean before = context.computeOnClient(mc -> module.isActive());
            attempt(context, module.name + " switch", mc -> module.toggle());
            context.waitTicks(4);
            attempt(context, module.name + " switch back", mc -> {
                if (module.isActive() != before) module.toggle();
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
            });
            context.waitTicks(1);

            if (context.computeOnClient(mc -> module.isActive()) != before) problems.add(module.name + " did not switch back");
            count++;
        }
        LOG.info("STEP {} modules switched, {} from the second set", count, all().stream().filter(module -> module instanceof WurstModule).count());
    }

    /** Opens the same save again and again, each time with other modules already on, as they are when you left them on. */
    private void reopen(ClientGameTestContext context, TestWorldSave save) {
        List<Module> modules = all().stream().filter(module -> !SKIP.contains(module.name)).toList();
        int size = 24;
        for (int from = -size; from < modules.size(); from += size) {
            List<Module> on = from < 0 ? List.of() : modules.subList(from, Math.min(from + size, modules.size()));
            List<Module> next = from + size >= modules.size() ? List.of() : modules.subList(from + size, Math.min(from + size * 2, modules.size()));
            LOG.info("TRY open the save with {}", on.stream().map(module -> module.name).toList());

            try (TestSingleplayerContext world = save.open()) {
                context.waitTicks(40);
                int active = context.computeOnClient(mc -> (int) on.stream().filter(Module::isActive).count());
                LOG.info("STEP save opened with {} modules on", active);
                for (Module module : on) attempt(context, module.name + " off", mc -> {
                    if (module.isActive()) module.toggle();
                });
                context.waitTicks(5);
                LOG.info("TRY turn on {}", next.stream().map(module -> module.name).toList());
                for (Module module : next) attempt(context, module.name + " on", mc -> {
                    if (!module.isActive()) module.toggle();
                });
                context.waitTicks(5);
                context.runOnClient(mc -> mc.gui.setScreen(null));
            }
        }
    }

    private void twins(ClientGameTestContext context) {
        Module meteor = Modules.get().get("flight");
        Module wurst = Modules.get().get("flight-alt");
        context.runOnClient(mc -> meteor.enable());
        context.waitTicks(2);
        context.runOnClient(mc -> wurst.enable());
        context.waitTicks(2);
        boolean right = context.computeOnClient(mc -> wurst.isActive() && !meteor.isActive());
        if (!right) problems.add("Turning on Flight Alt did not turn off Flight (" + Twins.class.getSimpleName() + ")");
        context.runOnClient(mc -> wurst.disable());
        LOG.info("STEP twins done");
    }

    /** The Rust modules are there, and one of them really moves the player. */
    private void rust(ClientGameTestContext context) {
        long count = all().stream().filter(module -> module instanceof RustModule).count();
        if (count == 0) {
            problems.add("The Rust modules did not start");
            return;
        }

        context.runOnClient(mc -> {
            mc.player.getAbilities().flying = false;
            Modules.get().get("auto-jump").enable();
        });
        boolean jumped = false;
        for (int i = 0; i < 100 && !jumped; i++) {
            context.waitTicks(1);
            jumped = context.computeOnClient(mc -> !mc.player.onGround() && mc.player.getDeltaMovement().y > 0.1);
        }
        context.runOnClient(mc -> Modules.get().get("auto-jump").disable());
        if (!jumped) problems.add("Auto Jump, written in Rust, did not jump");
        LOG.info("STEP {} Rust modules, auto jump jumped: {}", count, jumped);
    }

    /** Uses the real mouse, the way a player does: hover, left click, right click, and every control on a settings page. */
    private void clicks(ClientGameTestContext context, String where) {
        for (String page : List.of("all", "combat", "render")) {
            context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
            context.waitTicks(6);
            List<double[]> cards = spots(context, "WModuleCard");
            LOG.info("STEP {} {}: {} cards to click", where, page, cards.size());

            for (int i = 0; i < Math.min(cards.size(), 12); i++) {
                double[] card = cards.get(i);
                LOG.info("TRY {} {} left click card {}", where, page, i);
                point(context, card[0] + 30, card[1] + 20);
                List<String> before = context.computeOnClient(mc -> active());
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                context.waitTicks(3);
                boolean changed = !before.equals(context.computeOnClient(mc -> active()));
                if (changed) landed++;
                point(context, card[0] + 30, card[1] + 20);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                context.waitTicks(2);

                LOG.info("TRY {} {} right click card {}", where, page, i);
                context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
                context.waitTicks(3);
                point(context, card[0] + 30, card[1] + 20);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitTicks(4);
                if (context.computeOnClient(mc -> mc.gui.screen() instanceof BrokkenModulesScreen)) problems.add(where + " " + page + ": right clicking card " + i + " did not open settings");
                if (i < 4) controls(context, where + " " + page + " " + i);
                context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
                context.waitTicks(3);
            }

            LOG.info("TRY {} {} hover", where, page);
            point(context, cards.get(1)[0] + 30, cards.get(1)[1] + 20);
            context.waitTicks(40);
            context.takeScreenshot("hover_" + where.replace(' ', '_') + "_" + page);
        }

        LOG.info("STEP {} left clicks switched {} modules", where, landed);
        if (landed == 0) problems.add(where + ": no left click did anything");
        landed = 0;

        LOG.info("TRY {} settings icon", where);
        double[] card = spots(context, "WModuleCard").get(0);
        point(context, card[0] + card[2] - 78, card[1] + card[3] / 2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(4);
        if (context.computeOnClient(mc -> mc.gui.screen() instanceof BrokkenModulesScreen)) problems.add(where + ": the settings icon did not open settings");
        LOG.info("TRY {} escape", where);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(20);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(20);
        boolean inWorld = context.computeOnClient(mc -> mc.level != null);
        context.runOnClient(mc -> mc.gui.setScreen(inWorld ? null : new net.minecraft.client.gui.screens.TitleScreen()));
        context.waitTicks(5);
        LOG.info("STEP {} clicks done", where);
    }

    private int landed;

    private static List<String> active() {
        return all().stream().filter(Module::isActive).map(module -> module.name).toList();
    }

    private void controls(ClientGameTestContext context, String where) {
        for (String kind : List.of("WMeteorCheckbox", "WMeteorSlider", "WMeteorDropdown")) {
            List<double[]> found = spots(context, kind);
            for (int i = 0; i < Math.min(found.size(), 3); i++) {
                double[] spot = found.get(i);
                LOG.info("TRY {} {} {}", where, kind, i);
                point(context, spot[0] + spot[2] / 2, spot[1] + spot[3] / 2);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                context.waitTicks(3);
            }
        }
    }

    private void point(ClientGameTestContext context, double x, double y) {
        // Two moves: the scroll area notices the cursor on the first
        for (double at : new double[]{x - 2, x}) {
            context.getInput().setCursorPos(at, y);
            // The game skips mouse moves while its window has no focus, which is always so on the build machine
            context.runOnClient(mc -> {
                double scale = mc.getWindow().getGuiScale();
                if (mc.gui.screen() != null) mc.gui.screen().mouseMoved(at / scale, y / scale);
            });
            context.waitTicks(1);
        }
    }

    /** Where the widgets of one kind are on the open screen: x, y, width, height. */
    private List<double[]> spots(ClientGameTestContext context, String kind) {
        return context.computeOnClient(mc -> {
            List<double[]> found = new ArrayList<>();
            if (!(mc.gui.screen() instanceof WidgetScreen screen)) return found;
            try {
                java.lang.reflect.Field root = WidgetScreen.class.getDeclaredField("root");
                root.setAccessible(true);
                collect((WWidget) root.get(screen), kind, mc.getWindow().getHeight(), found);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            return found;
        });
    }

    private void collect(WWidget widget, String kind, int bottom, List<double[]> found) {
        if (widget.getClass().getSimpleName().equals(kind) && widget.y > 0 && widget.y + widget.height < bottom - 60) found.add(new double[]{widget.x, widget.y, widget.width, widget.height});
        if (widget instanceof WContainer container) container.cells.forEach(cell -> collect(cell.widget(), kind, bottom, found));
    }

    /** The old names may only appear on the About page. */
    private void names(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            for (Module module : Modules.get().getAll()) {
                name(module.name + " name", module.name);
                name(module.name + " title", module.title);
                name(module.name + " description", module.getDescription());
                name(module.name + " info", module.getInfoString());
                settings(module.name, module.settings);
                if (module instanceof WurstModule second) feature(module.name, second.feature);
            }
            for (Tab tab : Tabs.get()) name("tab", tab.name);
            settings("config", Config.get().settings);
            settings("hud", Hud.get().settings);
            settings("theme", GuiThemes.get().settings);
            for (String theme : GuiThemes.getNames()) name("theme", theme);
            for (var info : Hud.get().infos.values()) {
                name("hud element", info.name + " " + info.title + " " + info.description);
                for (var preset : info.presets) name("hud preset", preset.title);
                settings("hud element " + info.name, info.create().settings);
            }
            for (var command : Commands.COMMANDS) name("command", command.getName() + " " + command.getDescription());
            for (var command : WurstClient.INSTANCE.getCmds().getAllCmds()) {
                feature("command " + command.getName(), command);
                for (String line : command.getSyntax()) name("command " + command.getName(), line);
            }
            for (var other : WurstClient.INSTANCE.getOtfs().getAllOtfs()) feature("option " + other.getName(), other);

            Set<String> seen = new java.util.HashSet<>();
            for (Module module : Modules.get().getAll()) {
                if (!seen.add(module.name)) problems.add("Two modules are called " + module.name);
                if (!seen.add("title " + module.title)) problems.add("Two modules show as " + module.title);
            }
        });
        LOG.info("STEP names checked");
    }

    private void settings(String where, Settings settings) {
        for (SettingGroup group : settings) {
            name(where + " group", group.name);
            for (Setting<?> setting : group) {
                name(where + " setting", setting.name + " " + setting.title + " " + setting.description);
                name(where + " default of " + setting.name, String.valueOf(setting.getDefaultValue()).replaceAll("meteordevelopment[\\w.$]+@\\w+", "object"));
            }
        }
    }

    private void feature(String where, Feature feature) {
        name(where, feature.getName() + " " + feature.getDescription());
        for (var setting : feature.getSettings().values()) name(where + " setting", setting.getName() + " " + setting.getDescription());
    }

    private void name(String where, String text) {
        if (text == null) return;
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("meteor") || lower.contains("wurst")) problems.add("Old name in " + where + ": " + text);
    }

    private interface Action {
        void run(net.minecraft.client.Minecraft mc) throws Exception;
    }

    private void attempt(ClientGameTestContext context, String what, Action action) {
        context.runOnClient(mc -> {
            try {
                action.run(mc);
            } catch (Exception | LinkageError e) {
                LOG.error("Failed: {}", what, e);
                problems.add(what + ": " + e);
            }
        });
    }
}
