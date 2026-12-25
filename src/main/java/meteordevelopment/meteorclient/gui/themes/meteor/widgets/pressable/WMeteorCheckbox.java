/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Changed for Brokken Client Utility on 25 December 2026.
 */

package meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable;

import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorWidget;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;

public class WMeteorCheckbox extends WCheckbox implements MeteorWidget {
    private static final Color SWITCH_LINE = new Color(60, 56, 74);

    private double animProgress;

    public WMeteorCheckbox(boolean checked) {
        super(checked);
        animProgress = checked ? 1 : 0;
    }

    /** The pill shaped switch from Brokken Client. */
    @Override
    protected void onCalculateSize() {
        height = Math.round(theme.textHeight() + pad());
        width = Math.round(height * 1.75);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        animProgress += (checked ? 1 : -1) * delta * 10;
        animProgress = Math.clamp(animProgress, 0, 1);

        drawSwitch(renderer, theme(), x, y, width, height, animProgress, mouseOver);
    }

    public static void drawSwitch(GuiRenderer renderer, MeteorGuiTheme theme, double x, double y, double width, double height, double on, boolean hovered) {
        if (on > 0.5) renderer.rounded(x, y, width, height, height / 2, theme.checkboxColor.get());
        else renderer.roundedBox(x, y, width, height, height / 2, hovered ? theme.outlineColor.get(false, true) : SWITCH_LINE, theme.pageColor.get());

        double gap = Math.max(2, height * 0.18);
        double knob = height - gap * 2;
        renderer.rounded(x + gap + (width - gap * 2 - knob) * on, y + gap, knob, knob, knob / 2, on > 0.5 ? theme.titleTextColor.get() : theme.textSecondaryColor.get());
    }
}
