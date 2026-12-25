/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.gui;

import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.systems.modules.Module;

import java.util.List;

/** Module cards in two columns, or one when the window is narrow. */
final class WModuleGrid extends WContainer {
    private static final double GAP = 12, CARD_HEIGHT = 68;

    private final WBrokkenShell shell;

    WModuleGrid(WBrokkenShell shell) {
        this.shell = shell;
    }

    void show(List<Module> modules) {
        clear();
        for (Module module : modules) add(new WModuleCard(module));
        if (modules.isEmpty()) add(theme.label("Nothing here yet. Try another word or page.").color(theme.textSecondaryColor()));
    }

    private int columns() {
        return shell.contentWidth() < theme.scale(600) ? 1 : 2;
    }

    @Override
    protected void onCalculateSize() {
        width = shell.contentWidth();
        int rows = (cells.size() + columns() - 1) / columns();
        height = rows * theme.scale(CARD_HEIGHT + GAP);
    }

    @Override
    protected void onCalculateWidgetPositions() {
        int columns = columns();
        double gap = theme.scale(GAP);
        double cardWidth = (width - gap * (columns - 1)) / columns;

        for (int i = 0; i < cells.size(); i++) {
            Cell<?> cell = cells.get(i);
            WWidget card = cell.widget();
            card.x = cell.x = x + (i % columns) * (cardWidth + gap);
            card.y = cell.y = y + (double) (i / columns) * theme.scale(CARD_HEIGHT + GAP);
            card.width = cell.width = Math.floor(cardWidth);
            card.height = cell.height = theme.scale(CARD_HEIGHT);
        }
    }
}
