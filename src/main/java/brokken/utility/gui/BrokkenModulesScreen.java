/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.gui;

import brokken.utility.WurstModule;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import net.minecraft.client.input.KeyEvent;
import org.apache.commons.lang3.SystemUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Every module from both clients, one page per category, with a search box. */
public class BrokkenModulesScreen extends TabScreen {
    private static final int NO_MATCH = Integer.MAX_VALUE;
    private static final Comparator<Module> BY_NAME = Comparator.comparing((Module module) -> module.title, String.CASE_INSENSITIVE_ORDER)
        .thenComparing(module -> module instanceof WurstModule);

    /** Reopening the menu brings you back to where you were. */
    private static String lastPage = "all";

    private WTextBox search;
    private WModuleGrid grid;

    public BrokkenModulesScreen(GuiTheme theme) {
        this(theme, lastPage);
    }

    public BrokkenModulesScreen(GuiTheme theme, String page) {
        super(theme, Tabs.get().getFirst());
        lastPage = page;
    }

    static String pageOf(Category category) {
        return category.name.toLowerCase(Locale.ROOT);
    }

    void show(String page) {
        lastPage = page;
        reload();
    }

    @Override
    public void initWidgets() {
        List<Module> modules = pageModules();
        long active = modules.stream().filter(Module::isActive).count();
        String subtitle = switch (lastPage) {
            case "all" -> modules.size() + " modules from Meteor Client and Wurst Client. Right click one for its settings.";
            case "favorites" -> "Open a module's settings and click its star to keep it here.";
            default -> modules.size() + " modules, " + active + " on. Right click one for its settings.";
        };

        WBrokkenShell shell = add(new WBrokkenShell(tab, lastPage, title(), subtitle)).center().widget();

        search = shell.actions().add(theme.textBox("", "Search all modules")).minWidth(230).widget();
        search.action = this::fill;
        search.setFocused(true);

        grid = shell.content().add(new WModuleGrid(shell)).widget();
        fill();
    }

    private String title() {
        if (lastPage.equals("all")) return "All modules";
        if (lastPage.equals("favorites")) return "Favorites";
        for (Category category : Modules.loopCategories()) {
            if (pageOf(category).equals(lastPage)) return category.name;
        }
        return "Modules";
    }

    private void fill() {
        String wanted = simple(search.get());
        if (wanted.isEmpty()) {
            grid.show(pageModules());
            return;
        }

        record Match(Module module, int score) {}
        List<Match> matches = new ArrayList<>();
        for (Module module : visibleModules()) {
            int score = score(module, wanted);
            if (score != NO_MATCH) matches.add(new Match(module, score));
        }
        matches.sort(Comparator.comparingInt(Match::score).thenComparing(Match::module, BY_NAME));
        grid.show(matches.stream().map(Match::module).toList());
    }

    private static List<Module> visibleModules() {
        List<Module> hidden = Config.get().hiddenModules.get();
        List<Module> modules = new ArrayList<>(Modules.get().getAll());
        modules.removeIf(hidden::contains);
        modules.sort(BY_NAME);
        return modules;
    }

    private static List<Module> pageModules() {
        List<Module> modules = visibleModules();
        switch (lastPage) {
            case "all" -> {
            }
            case "favorites" -> modules.removeIf(module -> !module.favorite);
            default -> modules.removeIf(module -> !pageOf(module.category).equals(lastPage));
        }
        return modules;
    }

    // Search

    /** Best matches first: name, other names, settings, then description. */
    private static int score(Module module, String wanted) {
        String name = simple(module.title);
        if (name.equals(wanted)) return 0;
        if (name.startsWith(wanted)) return 1;
        if (name.contains(wanted)) return 2;
        for (String alias : module.aliases) {
            if (simple(alias).contains(wanted)) return 3;
        }
        if (module instanceof WurstModule wurst) {
            for (String setting : wurst.feature.getSettings().keySet()) {
                if (simple(setting).contains(wanted)) return 4;
            }
        }
        for (SettingGroup group : module.settings) {
            for (Setting<?> setting : group) {
                if (simple(setting.title).contains(wanted)) return 4;
            }
        }
        return simple(module.getDescription()).contains(wanted) ? 5 : NO_MATCH;
    }

    /** "Kill Aura", "killaura" and "kill-aura" all look the same to the search. */
    private static String simple(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(c)) result.append(c);
        }
        return result.toString();
    }

    // Keys

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (locked) return false;

        int modifier = SystemUtils.IS_OS_MAC ? InputConstants.MOD_SUPER : InputConstants.MOD_CONTROL;
        if (input.key() == InputConstants.KEY_F && Input.modsMatch(input.modifiers(), modifier)) {
            search.setFocused(true);
            search.setCursorMax();
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean toClipboard() {
        return NbtUtils.toClipboard(Modules.get());
    }

    @Override
    public boolean fromClipboard() {
        return NbtUtils.fromClipboard(Modules.get());
    }
}
