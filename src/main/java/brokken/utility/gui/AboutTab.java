/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.gui;

import com.mojang.blaze3d.Blaze3D;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.tabs.WindowTabScreen;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import net.minecraft.client.gui.screens.Screen;

import java.net.URI;

/**
 * The one place in the client that credits the code it is built on.
 * The licenses of both projects require telling players about them, so this page has to stay.
 */
public class AboutTab extends Tab {
    private static final String SOURCE = "https://github.com/jacksbrickstore-source/brokken-client-utility";

    public AboutTab() {
        super("About");
    }

    @Override
    public TabScreen createScreen(GuiTheme theme) {
        return new AboutScreen(theme, this);
    }

    @Override
    public boolean isScreen(Screen screen) {
        return screen instanceof AboutScreen;
    }

    private static class AboutScreen extends WindowTabScreen {
        private AboutScreen(GuiTheme theme, Tab tab) {
            super(theme, tab);
        }

        @Override
        public void initWidgets() {
            add(theme.label("Brokken Client Utility " + MeteorClient.VERSION, true));
            add(theme.label("Free software under the GNU General Public License, version 3. You may share and change it under that license. It comes with no warranty.", 760)).padTop(4);

            add(theme.label("Credits", true)).padTop(16);
            add(theme.label("This client uses code from these projects. Neither team made or endorses it.", 760).color(theme.textSecondaryColor())).padTop(4);
            add(theme.label("Meteor Client, copyright (c) Meteor Development")).padTop(4);
            add(theme.label("Wurst Client, copyright (c) 2014-2026 Wurst-Imperium and contributors"));

            WHorizontalList links = add(theme.horizontalList()).padTop(16).widget();
            links.add(theme.button("Source code")).widget().action = () -> Blaze3D.openUri(URI.create(SOURCE));
            links.add(theme.button("License")).padLeft(6).widget().action = () -> Blaze3D.openUri(URI.create("https://www.gnu.org/licenses/gpl-3.0.html"));
        }
    }
}
