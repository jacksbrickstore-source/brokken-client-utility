/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.wurstclient.Feature;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.Setting;

/**
 * Shows one Wurst feature as a module, so it gets the same menu, search, keybinds and HUD entry as the Meteor ones.
 * Wurst stays in charge of whether it is on and of its settings. This class only stores the keybind and favorite.
 */
public final class WurstModule extends Module {
    public final Feature feature;

    WurstModule(Category category, Feature feature, String title) {
        super(category, "wurst-" + feature.getName().toLowerCase().replace(' ', '-'), title, "", searchAliases(feature));
        this.feature = feature;
        this.autoSubscribe = false;
    }

    private static String[] searchAliases(Feature feature) {
        String tags = feature.getSearchTags();
        return tags.isEmpty() ? new String[0] : tags.split("\u00a7");
    }

    @Override
    public boolean isActive() {
        return feature != null && feature.isEnabled();
    }

    /** Wurst features expect a loaded world. Other Wurst options, like NoTelemetry, work anywhere. */
    public boolean canToggle() {
        return !(feature instanceof Hack) || mc.player != null;
    }

    @Override
    public void toggle() {
        if (canToggle()) feature.doPrimaryAction();
    }

    /** Called by Wurst after a feature turned on or off, whatever caused it. */
    void stateChanged() {
        Modules modules = Modules.get();
        if (modules == null) return;

        if (isActive()) {
            Twins.turnedOn(this);
            modules.addActive(this);
        } else {
            modules.removeActive(this);
        }
    }

    @Override
    public String getDescription() {
        String text = ChatFormatting.stripFormatting(feature.getDescription());
        return text == null ? "" : text;
    }

    @Override
    public String getInfoString() {
        // Wurst puts live details in the display name, like "Flight [Speed 2]"
        if (!(feature instanceof Hack hack)) return null;
        String name = hack.getRenderName();
        if (name == null || !name.startsWith(hack.getName()) || name.length() <= hack.getName().length()) return null;
        String info = name.substring(hack.getName().length()).trim();
        if (info.startsWith("[") && info.endsWith("]")) info = info.substring(1, info.length() - 1);
        return info.isEmpty() ? null : info;
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        return feature.getSettings().isEmpty() ? null : new WWurstSettings(theme, feature);
    }

    /**
     * In a world, loading a profile switches Wurst modules like any other. At startup Wurst restores its own state,
     * and its always-on options, like NoTelemetry, are never changed in bulk.
     */
    public boolean followsProfiles() {
        return feature instanceof Hack && mc.player != null;
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = super.toTag();
        JsonObject saved = new JsonObject();
        for (Setting setting : feature.getSettings().values()) saved.add(setting.getName(), setting.toJson());
        tag.putString("wurstSettings", saved.toString());
        return tag;
    }

    @Override
    public Module fromTag(CompoundTag tag) {
        CompoundTag copy = tag.copy();
        if (followsProfiles()) loadSettings(tag.getStringOr("wurstSettings", ""));
        else copy.putBoolean("active", isActive());
        return super.fromTag(copy);
    }

    private void loadSettings(String text) {
        if (text.isEmpty()) return;
        try {
            JsonObject saved = JsonParser.parseString(text).getAsJsonObject();
            for (Setting setting : feature.getSettings().values()) {
                if (saved.has(setting.getName())) setting.fromJson(saved.get(setting.getName()));
            }
        } catch (RuntimeException e) {
            MeteorClient.LOG.warn("Could not load the saved settings of {}", name, e);
        }
    }
}
