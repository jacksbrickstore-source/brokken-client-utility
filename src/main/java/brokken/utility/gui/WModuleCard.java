/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.gui;

import brokken.utility.WurstModule;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorWidget;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable.WMeteorCheckbox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** One module: name, addon if it comes from one, what it does, its settings and its switch. */
final class WModuleCard extends WPressable implements MeteorWidget {
    private static final double PAD = 16, TAG_SIZE = 0.72, TEXT_SIZE = 0.84;

    private final Module module;
    private final String source;

    private String shortText = "";
    private double shortTextWidth = -1;
    private double switchProgress;
    private double worldHint;
    private boolean overSettings;

    WModuleCard(Module module) {
        this.module = module;
        this.source = module instanceof WurstModule || module.addon == null || module.addon == MeteorClient.ADDON ? "" : module.addon.name;
        this.switchProgress = module.isActive() ? 1 : 0;
    }

    private double switchWidth() {
        return theme.scale(38);
    }

    private double switchHeight() {
        return theme.scale(21);
    }

    private double settingsX() {
        return x + width - theme.scale(PAD) - switchWidth() - theme.scale(34);
    }

    @Override
    public void onMouseMoved(double mouseX, double mouseY, double lastMouseX, double lastMouseY) {
        double from = settingsX() - theme.scale(6);
        overSettings = mouseOver && mouseX >= from && mouseX <= from + theme.scale(32);
    }

    @Override
    protected void onPressed(int button) {
        if (button == InputConstants.MOUSE_BUTTON_RIGHT || overSettings) {
            WBrokkenShell.keepMouse(() -> mc.gui.setScreen(theme.moduleScreen(module)));
        } else if (module instanceof WurstModule wurst && !wurst.canToggle()) {
            worldHint = 2.5;
        } else {
            module.toggle();
        }
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        MeteorGuiTheme theme = theme();
        boolean active = module.isActive();
        switchProgress = Math.clamp(switchProgress + (active ? 1 : -1) * delta * 10, 0, 1);
        worldHint = Math.max(0, worldHint - delta);

        Color line = active ? WBrokkenShell.mix(theme.outlineColor.get(), theme.accentColor.get(), mouseOver ? 0.75 : 0.5) : theme.outlineColor.get(false, mouseOver);
        renderer.roundedBox(x, y, width, height, theme.scale(12), line, theme.backgroundColor.get());

        // Name and source
        double left = x + theme.scale(PAD);
        double nameY = y + theme.scale(13);
        renderer.text(module.title, left, nameY, theme.textColor(), false);
        double after = left + theme.textWidth(module.title) + theme.scale(9);
        if (module.favorite) {
            double star = theme.scale(14);
            renderer.navIcon("favorites", after, nameY + theme.scale(3), star, theme.favoriteColor.get());
            after += star + theme.scale(6);
        }
        if (!source.isEmpty()) renderer.text(source, after, nameY + theme.scale(5), WBrokkenShell.mix(theme.backgroundColor.get(), theme.textSecondaryColor(), 0.7), TAG_SIZE);

        // Description
        double textY = y + theme.scale(39);
        if (worldHint > 0) renderer.text("Join a world to use this one", left, textY, WBrokkenShell.light(theme), TEXT_SIZE);
        else renderer.text(fit(settingsX() - theme.scale(12) - left), left, textY, theme.textSecondaryColor(), TEXT_SIZE);

        // Settings and switch
        double icon = theme.scale(20);
        renderer.navIcon("options", settingsX(), y + (height - icon) / 2, icon, overSettings ? WBrokkenShell.light(theme) : theme.textSecondaryColor());
        WMeteorCheckbox.drawSwitch(renderer, theme, x + width - theme.scale(PAD) - switchWidth(), y + (height - switchHeight()) / 2, switchWidth(), switchHeight(), switchProgress, mouseOver && !overSettings);
    }

    /** The description on one line, cut short with dots when the card is too small. */
    private String fit(double maxWidth) {
        if (maxWidth == shortTextWidth) return shortText;
        shortTextWidth = maxWidth;

        // The full text shows on hover only when it does not fit
        tooltip = null;
        String text = module.getDescription().replace('\n', ' ').trim();
        if (theme.textWidth(text) * TEXT_SIZE <= maxWidth) return shortText = text;

        int low = 0, high = text.length();
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (theme.textWidth(text.substring(0, middle) + "...") * TEXT_SIZE <= maxWidth) low = middle;
            else high = middle - 1;
        }
        tooltip = module.getDescription();
        return shortText = text.substring(0, low).trim() + "...";
    }
}
