/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility;

import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.wurstclient.Feature;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.Hack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The bridge between the two module systems. */
public final class WurstModules {
    /** These only open or color Wurst's own menus, which the Brokken menu replaces. */
    private static final Set<String> MENU_ONLY = Set.of("ClickGUI", "Navigator", "TooManyHax", "RainbowUI");

    private static final Map<Feature, WurstModule> BY_FEATURE = new HashMap<>();

    private WurstModules() {
    }

    /** Adds every Wurst feature to the shared module list. Wurst has already started by the time this runs. */
    public static void register(Modules modules) {
        BY_FEATURE.clear();

        for (Hack hack : WurstClient.INSTANCE.getHax().getAllHax()) {
            if (!MENU_ONLY.contains(hack.getName())) add(modules, category(hack.getCategory()), hack);
        }

        add(modules, Categories.Misc, WurstClient.INSTANCE.getOtfs().noTelemetryOtf);
        add(modules, Categories.Misc, WurstClient.INSTANCE.getOtfs().vanillaSpoofOtf);
        add(modules, Categories.Chat, WurstClient.INSTANCE.getOtfs().noChatReportsOtf);
    }

    private static void add(Modules modules, Category category, Feature feature) {
        String title = title(feature.getName());
        String name = title.toLowerCase(Locale.ROOT).replace(' ', '-');

        // Both sets have a Flight, a Freecam and so on. The second one is called "Alt".
        String plain = simple(title);
        if (modules.getAll().stream().anyMatch(other -> other.name.equals(name) || simple(other.title).equals(plain))) {
            title += " Alt";
        }
        String id = title.toLowerCase(Locale.ROOT).replace(' ', '-');

        WurstModule module = new WurstModule(category, feature, id, title);
        BY_FEATURE.put(feature, module);
        modules.add(module);
    }

    private static Category category(net.wurstclient.Category category) {
        if (category == null) return Categories.Misc;
        return switch (category) {
            case COMBAT -> Categories.Combat;
            case MOVEMENT -> Categories.Movement;
            case RENDER -> Categories.Render;
            case BLOCKS -> Categories.World;
            case CHAT -> Categories.Chat;
            case ITEMS -> Categories.ItemTools;
            case FUN -> Categories.Fun;
            case OTHER -> Categories.Misc;
        };
    }

    /** "AutoSprint" becomes "Auto Sprint", "MobESP" becomes "Mob ESP". */
    static String title(String name) {
        return name.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", " ").replace("  ", " ");
    }

    private static String simple(String text) {
        return text.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }

    /** Version 1.0.0 saved these modules as "wurst-autosprint". */
    public static Module byOldName(String name) {
        if (!name.startsWith("wurst-")) return null;
        for (WurstModule module : BY_FEATURE.values()) {
            if (name.equals("wurst-" + module.feature.getName().toLowerCase(Locale.ROOT).replace(' ', '-'))) return module;
        }
        return null;
    }

    public static void onHackToggled(Hack hack) {
        WurstModule module = BY_FEATURE.get(hack);
        if (module != null) module.stateChanged();
    }

    /** Wurst's Panic turns Meteor modules off too. */
    public static void disableMeteorModules() {
        for (Module module : new ArrayList<>(Modules.get().getActive())) {
            if (!(module instanceof WurstModule)) module.disable();
        }
    }

    /** Friends added in the Brokken menu are friends for Wurst modules as well. */
    public static boolean isMeteorFriend(String name) {
        Friends friends = Friends.get();
        return friends != null && name != null && friends.get(name) != null;
    }

    public static boolean autoReconnectEnabled() {
        return WurstClient.INSTANCE.getHax().autoReconnectHack.isEnabled();
    }

    public static int autoReconnectTicks() {
        return WurstClient.INSTANCE.getHax().autoReconnectHack.getWaitTicks();
    }
}
