/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility;

import brokken.utility.rust.RustModule;
import brokken.utility.rust.RustModules;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventBus;
import meteordevelopment.orbit.ICancellable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Turns off the module that caused an error, so one broken module does not close the game. */
public final class CrashGuard {
    /** What was caught since the game started, for the tests. */
    public static final List<String> CAUGHT = new CopyOnWriteArrayList<>();

    private CrashGuard() {
    }

    /** Returns false when no running module is to blame, and then the error should go on as usual. */
    public static boolean handle(Throwable error) {
        if (!(error instanceof Exception || error instanceof LinkageError)) return false;

        Modules modules = Modules.get();
        if (modules == null) return false;

        List<Module> guilty = new ArrayList<>();
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            for (StackTraceElement line : cause.getStackTrace()) {
                for (Module module : modules.getAll()) {
                    Class<?> code = module instanceof WurstModule wurst ? wurst.feature.getClass() : module.getClass();
                    boolean match = line.getClassName().equals(code.getName()) || line.getClassName().startsWith(code.getName() + "$");
                    // Rust modules share one class, so only the one that is running can be to blame
                    if (module instanceof RustModule && !RustModules.isRunning(module)) continue;
                    if (match && module.isActive() && !guilty.contains(module)) guilty.add(module);
                }
            }
        }
        if (guilty.isEmpty()) return false;

        for (Module module : guilty) {
            CAUGHT.add(module.name + ": " + error);
            MeteorClient.LOG.error("{} caused an error and was turned off", module.title, error);
            try {
                module.disable();
            } catch (RuntimeException e) {
                MeteorClient.LOG.error("{} could not be turned off cleanly", module.title, e);
            }
            if (mc.level != null) ChatUtils.error("%s ran into an error and was turned off. The details are in latest.log.", module.title);
        }
        return true;
    }

    /** For clicks and keys in the menu: write the error down and stay open. */
    public static void inMenu(String doing, Throwable error) {
        CAUGHT.add("menu, " + doing + ": " + error);
        MeteorClient.LOG.error("Error in the menu while {}", doing, error);
        if (mc.level != null) ChatUtils.error("That did not work. The details are in latest.log.");
    }

    public static class GuardedEventBus extends EventBus {
        @Override
        public <T> T post(T event) {
            try {
                return super.post(event);
            } catch (Exception | LinkageError e) {
                if (!handle(e)) throw e;
                return event;
            }
        }

        @Override
        public <T extends ICancellable> T post(T event) {
            try {
                return super.post(event);
            } catch (Exception | LinkageError e) {
                if (!handle(e)) throw e;
                return event;
            }
        }
    }
}
