/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Changed for Brokken Client Utility on 25 December 2026.
 */

package meteordevelopment.meteorclient.gui.tabs;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import brokken.utility.gui.WBrokkenShell;

public abstract class WindowTabScreen extends TabScreen {
    protected final WBrokkenShell shell;

    public WindowTabScreen(GuiTheme theme, Tab tab) {
        super(theme, tab);

        shell = super.add(new WBrokkenShell(tab, null, tab.name, WBrokkenShell.describe(tab))).center().widget();
    }

    @Override
    public <W extends WWidget> Cell<W> add(W widget) {
        return shell.content().add(widget);
    }

    @Override
    public void clear() {
        shell.content().clear();
    }
}
