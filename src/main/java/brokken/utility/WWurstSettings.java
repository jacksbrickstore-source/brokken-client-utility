/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.widgets.WLabel;
import meteordevelopment.meteorclient.gui.widgets.WQuad;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WSlider;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.wurstclient.Feature;
import net.wurstclient.clickgui.screens.EditBlockListScreen;
import net.wurstclient.clickgui.screens.EditBlockScreen;
import net.wurstclient.clickgui.screens.EditBookOffersScreen;
import net.wurstclient.clickgui.screens.EditColorScreen;
import net.wurstclient.clickgui.screens.EditItemListScreen;
import net.wurstclient.clickgui.screens.SelectFileScreen;
import net.wurstclient.settings.BlockListSetting;
import net.wurstclient.settings.BlockSetting;
import net.wurstclient.settings.BookOffersSetting;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.ColorSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.FileSetting;
import net.wurstclient.settings.ItemListSetting;
import net.wurstclient.settings.PlantTypeSetting;
import net.wurstclient.settings.Setting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.TextFieldSetting;
import net.wurstclient.settings.ToggleAllPlantTypesSetting;

import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Every Wurst setting type, drawn with the Brokken menu's own switches, sliders and dropdowns. */
public final class WWurstSettings extends WTable {
    private final Feature feature;

    public WWurstSettings(GuiTheme theme, Feature feature) {
        this.theme = theme;
        this.feature = feature;
    }

    @Override
    public void init() {
        build();
    }

    private void build() {
        clear();
        for (Setting setting : feature.getSettings().values()) {
            WLabel name = add(theme.label(setting.getName())).widget();
            String tip = ChatFormatting.stripFormatting(setting.getDescription());
            if (tip != null && !tip.isBlank()) name.tooltip = tip;

            WHorizontalList row = add(theme.horizontalList()).expandX().widget();
            control(row, setting);

            WButton reset = add(theme.button(GuiRenderer.RESET)).widget();
            reset.tooltip = "Reset";
            reset.action = () -> {
                setting.resetToDefault();
                build();
            };
            row();
        }
    }

    private void control(WHorizontalList row, Setting setting) {
        switch (setting) {
            case CheckboxSetting s -> toggle(row, s.isChecked(), s::setChecked, s::isChecked);
            case SliderSetting s -> slider(row, s);
            case EnumSetting<?> s -> choice(row, s);
            case ColorSetting s -> color(row, s);
            case TextFieldSetting s -> {
                WTextBox box = row.add(theme.textBox(s.getValue())).minWidth(260).expandX().widget();
                box.action = () -> s.setValue(box.get());
            }
            case PlantTypeSetting s -> {
                row.add(theme.label("Harvest"));
                toggle(row, s.isHarvestingEnabled(), s::setHarvestingEnabled, s::isHarvestingEnabled);
                row.add(theme.label("Replant")).padLeft(10);
                toggle(row, s.isReplantingEnabled(), s::setReplantingEnabled, s::isReplantingEnabled);
            }
            case ToggleAllPlantTypesSetting s -> {
                // Null means mixed, which counts as off here
                row.add(theme.label("Harvest"));
                toggle(row, Boolean.TRUE.equals(s.isHarvestingEnabled()), on -> {
                    s.setHarvestingEnabled(on);
                    build();
                }, null);
                row.add(theme.label("Replant")).padLeft(10);
                toggle(row, Boolean.TRUE.equals(s.isReplantingEnabled()), on -> {
                    s.setReplantingEnabled(on);
                    build();
                }, null);
            }
            case BlockListSetting s -> editor(row, s.size() + " blocks", back -> new EditBlockListScreen(back, s));
            case ItemListSetting s -> editor(row, s.getItemNames().size() + " items", back -> new EditItemListScreen(back, s));
            case BookOffersSetting s -> editor(row, s.getOffers().size() + " books", back -> new EditBookOffersScreen(back, s));
            case BlockSetting s -> editor(row, s.getShortBlockName(), back -> new EditBlockScreen(back, s));
            case FileSetting s -> editor(row, s.getSelectedFileName(), back -> new SelectFileScreen(back, s));
            default -> row.add(theme.label("Change this one with commands").color(theme.textSecondaryColor()));
        }
    }

    private interface Reader {
        boolean get();
    }

    private void toggle(WHorizontalList row, boolean on, Consumer<Boolean> set, Reader readBack) {
        WCheckbox box = row.add(theme.checkbox(on)).widget();
        box.action = () -> {
            set.accept(box.checked);
            // A setting can be locked by another one. Show what it really is.
            if (readBack != null) box.checked = readBack.get();
        };
    }

    private void slider(WHorizontalList row, SliderSetting s) {
        WSlider slider = row.add(theme.slider(s.getValue(), s.getMinimum(), s.getMaximum())).minWidth(240).expandX().widget();
        WLabel value = row.add(theme.label(s.getValueString())).minWidth(64).widget();
        slider.action = () -> {
            s.setValue(slider.get());
            value.set(s.getValueString());
        };
        slider.actionOnRelease = () -> slider.set(s.getValue());
    }

    private <T extends Enum<T>> void choice(WHorizontalList row, EnumSetting<T> s) {
        WDropdown<T> menu = row.add(theme.dropdown(s.getValues(), s.getSelected())).widget();
        menu.action = () -> {
            s.setSelected(menu.get());
            menu.set(s.getSelected());
        };
    }

    private void color(WHorizontalList row, ColorSetting s) {
        WQuad swatch = row.add(theme.quad(new Color(s.getRed(), s.getGreen(), s.getBlue()))).widget();
        swatch.minWidth = 32;
        editor(row, String.format("#%06X", s.getColorI() & 0xFFFFFF), back -> new EditColorScreen(back, s));
    }

    private void editor(WHorizontalList row, String text, UnaryOperator<Screen> open) {
        WWidget label = theme.label(text);
        row.add(label);
        row.add(theme.button("Edit")).expandCellX().right().widget().action = () -> mc.gui.setScreen(open.apply(mc.gui.screen()));
    }
}
