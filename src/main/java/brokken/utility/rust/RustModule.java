/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.rust;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IVisible;
import meteordevelopment.meteorclient.settings.ProvidedStringSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.world.Timer;
import meteordevelopment.orbit.EventHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.DoubleSupplier;

/** A module whose behavior is written in Rust. This class only shows its settings and carries out what it asks for. */
public final class RustModule extends Module {
    private final RustCore core;
    private final int index;
    private final List<DoubleSupplier> values = new ArrayList<>();
    private boolean failed;

    RustModule(RustCore core, int index, Category category, JsonObject about) {
        super(category, about.get("name").getAsString(), about.get("description").getAsString());
        this.core = core;
        this.index = index;

        SettingGroup group = settings.getDefaultGroup();
        for (JsonElement setting : about.getAsJsonArray("settings")) add(group, setting.getAsJsonObject());
    }

    private void add(SettingGroup group, JsonObject about) {
        String name = about.get("name").getAsString();
        String description = about.get("description").getAsString();
        double normal = about.get("default").getAsDouble();
        IVisible visible = visible(about);

        switch (about.get("kind").getAsString()) {
            case "switch" -> {
                Setting<Boolean> setting = group.add(new BoolSetting.Builder().name(name).description(description).defaultValue(normal != 0).visible(visible).build());
                values.add(() -> setting.get() ? 1 : 0);
            }
            case "number" -> {
                DoubleSetting.Builder builder = new DoubleSetting.Builder().name(name).description(description).defaultValue(normal).visible(visible);
                if (!about.get("min").isJsonNull()) builder.min(about.get("min").getAsDouble());
                if (!about.get("max").isJsonNull()) builder.max(about.get("max").getAsDouble());
                if (!about.get("sliderMax").isJsonNull()) builder.sliderMax(about.get("sliderMax").getAsDouble());
                Setting<Double> setting = group.add(builder.build());
                values.add(setting::get);
            }
            case "choice" -> {
                JsonArray list = about.getAsJsonArray("choices");
                String[] choices = new String[list.size()];
                for (int i = 0; i < choices.length; i++) choices[i] = list.get(i).getAsString();
                Setting<String> setting = group.add(new ProvidedStringSetting.Builder().name(name).description(description).supplier(() -> choices).defaultValue(choices[(int) normal]).visible(visible).build());
                values.add(() -> Math.max(0, Arrays.asList(choices).indexOf(setting.get())));
            }
            default -> throw new IllegalArgumentException("Unknown setting kind in " + this.name + ": " + about);
        }
    }

    private IVisible visible(JsonObject about) {
        if (!about.has("when")) return null;
        String other = about.get("when").getAsString();
        boolean on = about.get("whenOn").getAsBoolean();
        return () -> settings.get(other) instanceof BoolSetting setting && setting.get() == on;
    }

    @Override
    public void onActivate() {
        failed = false;
        run(RustCore.ENABLE);
    }

    @Override
    public void onDeactivate() {
        run(RustCore.DISABLE);
    }

    @EventHandler
    private void beforeTick(TickEvent.Pre event) {
        run(RustCore.BEFORE_TICK);
    }

    @EventHandler
    private void afterTick(TickEvent.Post event) {
        run(RustCore.AFTER_TICK);
    }

    private void run(int moment) {
        if (failed || mc.player == null || mc.level == null) return;

        double[] numbers = new double[values.size()];
        for (int i = 0; i < numbers.length; i++) numbers[i] = values.get(i).getAsDouble();

        RustModule before = RustModules.current;
        RustModules.current = this;
        RustModules.fillState();
        failed = !core.run(index, moment, numbers);
        RustModules.current = before;

        if (failed) {
            error("Turned off because of a bug in its Rust code. The message above says what went wrong.");
            if (moment != RustCore.DISABLE && isActive()) toggle();
            return;
        }

        // The bits and the order match RawChanges in rust/src/ffi.rs. Read everything before acting on it,
        // because acting can start another module.
        boolean move = core.changed(0), moveVehicle = core.changed(1), timer = core.changed(2), jump = core.changed(3), turnOff = core.changed(4);
        double x = core.change(1), y = core.change(2), z = core.change(3);
        double vx = core.change(4), vy = core.change(5), vz = core.change(6);
        double speed = core.change(7);

        if (move) mc.player.setDeltaMovement(x, y, z);
        if (moveVehicle && mc.player.getVehicle() != null) mc.player.getVehicle().setDeltaMovement(vx, vy, vz);
        if (timer) Modules.get().get(Timer.class).setOverride(speed);
        if (jump) mc.player.jumpFromGround();
        if (turnOff && isActive() && moment != RustCore.DISABLE) toggle();
    }
}
