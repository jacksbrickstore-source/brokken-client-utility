/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;

/**
 * Both clients ship their own Flight, Freecam, Kill Aura and so on. Two of the same kind fight each other,
 * so turning one on turns its twin off.
 */
public final class Twins {
    /** Wurst names on the left whose Meteor twin has a different name. */
    private static final Map<String, String> SAME_THING = Map.ofEntries(
        Map.entry("autosprint", "sprint"),
        Map.entry("antiknockback", "velocity"),
        Map.entry("noslowdown", "noslow"),
        Map.entry("scaffoldwalk", "scaffold"),
        Map.entry("speedhack", "speed"),
        Map.entry("fastladder", "fastclimb"),
        Map.entry("invwalk", "guimove"),
        Map.entry("extraelytra", "elytrafly"),
        Map.entry("autoleave", "autolog"),
        Map.entry("autosword", "autoweapon"),
        Map.entry("chestesp", "storageesp"),
        Map.entry("mobspawnesp", "lightoverlay"),
        Map.entry("creativeflight", "flight")
    );

    private static boolean busy;

    private Twins() {
    }

    public static void turnedOn(Module module) {
        Modules modules = Modules.get();
        if (busy || modules == null) return;

        busy = true;
        try {
            String kind = kind(module);
            for (Module other : new ArrayList<>(modules.getActive())) {
                boolean otherClient = (other instanceof WurstModule) != (module instanceof WurstModule);
                if (otherClient && kind(other).equals(kind)) other.disable();
            }
        } finally {
            busy = false;
        }
    }

    static String kind(Module module) {
        String name = module instanceof WurstModule wurst ? wurst.feature.getName() : module.name;
        name = name.toLowerCase(Locale.ROOT).replace("-", "").replace(" ", "");
        return SAME_THING.getOrDefault(name, name);
    }
}
