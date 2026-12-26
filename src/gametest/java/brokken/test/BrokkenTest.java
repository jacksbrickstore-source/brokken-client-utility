/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.test;

import brokken.utility.Twins;
import brokken.utility.WurstModule;
import brokken.utility.gui.BrokkenModulesScreen;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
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
    private static final Set<String> SKIP = Set.of("auto-log", "wurst-autoleave", "wurst-panic", "swarm", "discord-presence");

    private final List<String> problems = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        LOG.info("STEP title screen reached");
        context.takeScreenshot("title");

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            LOG.info("STEP world loaded");

            menu(context);
            settings(context);
            modules(context);
            twins(context);
        }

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
        LOG.info("STEP {} modules switched, {} of them Wurst", count, all().stream().filter(module -> module instanceof WurstModule).count());
    }

    private void twins(ClientGameTestContext context) {
        Module meteor = Modules.get().get("flight");
        Module wurst = Modules.get().get("wurst-flight");
        context.runOnClient(mc -> meteor.enable());
        context.waitTicks(2);
        context.runOnClient(mc -> wurst.enable());
        context.waitTicks(2);
        boolean right = context.computeOnClient(mc -> wurst.isActive() && !meteor.isActive());
        if (!right) problems.add("Turning on Wurst Flight did not turn off Meteor Flight (" + Twins.class.getSimpleName() + ")");
        context.runOnClient(mc -> wurst.disable());
        LOG.info("STEP twins done");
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
