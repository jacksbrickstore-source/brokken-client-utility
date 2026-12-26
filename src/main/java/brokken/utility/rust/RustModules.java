/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.rust;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.mixin.LivingEntityAccessor;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.Freecam;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Starts the Rust library, adds its modules to the menu, and tells it about the game. */
public final class RustModules {
    private static RustCore core;

    /** The module that is running, for messages. */
    static RustModule current;

    private RustModules() {
    }

    public static boolean isRunning(Module module) {
        return module == current;
    }

    public static void register(Modules modules) {
        try {
            Path library = RustCore.unpack(MeteorClient.FOLDER.toPath().resolve("native"));
            core = RustCore.load(library, new GameHost());
        } catch (Exception e) {
            // The rest of the client works without it
            MeteorClient.LOG.error("The Rust modules could not start", e);
            return;
        }

        JsonArray list = core.modules();
        for (int i = 0; i < list.size(); i++) {
            JsonObject module = list.get(i).getAsJsonObject();
            modules.add(new RustModule(core, i, category(module.get("category").getAsString()), module));
        }
        MeteorClient.LOG.info("Started {} Rust modules", list.size());
    }

    private static Category category(String name) {
        return switch (name) {
            case "Combat" -> Categories.Combat;
            case "Player" -> Categories.Player;
            case "Movement" -> Categories.Movement;
            case "Render" -> Categories.Render;
            case "World" -> Categories.World;
            case "Chat" -> Categories.Chat;
            case "Items" -> Categories.ItemTools;
            case "Fun" -> Categories.Fun;
            default -> Categories.Misc;
        };
    }

    // Telling Rust about the game. The bits and the order match rust/src/ffi.rs.

    static void fillState() {
        core.clear();
        if (mc.player == null || mc.level == null) return;

        core.flags(0, bits(
            mc.player.isShiftKeyDown(),
            mc.player.isSprinting(),
            ((LivingEntityAccessor) mc.player).meteor$isJumping(),
            mc.player.horizontalCollision,
            mc.player.onClimbable(),
            mc.player.isSuppressingSlidingDownLadder(),
            mc.player.getInBlockState().is(Blocks.POWDER_SNOW) && PowderSnowBlock.canEntityWalkOnPowderSnow(mc.player),
            mc.options.keyJump.isDown(),
            mc.options.keyShift.isDown(),
            mc.gui.screen() != null,
            Modules.get().isActive(Freecam.class)
        ));
        core.number(1, mc.player.getYRot());
        core.number(2, mc.player.getXRot());
        core.number(3, mc.player.zza);
        core.number(4, mc.player.xxa);
        core.number(5, mc.level.getMinY());
        fillBody(RustCore.PLAYER, mc.player);
        if (mc.player.getVehicle() != null) fillBody(RustCore.VEHICLE, mc.player.getVehicle());
    }

    private static void fillBody(int at, Entity entity) {
        // The first bit says there is a body at all
        core.flags(at, bits(true, entity.onGround(), entity.isUnderWater(), entity.isInLava(), entity.noPhysics));
        core.number(at + 1, entity.getX());
        core.number(at + 2, entity.getY());
        core.number(at + 3, entity.getZ());
        Vec3 velocity = entity.getDeltaMovement();
        core.number(at + 4, velocity.x);
        core.number(at + 5, velocity.y);
        core.number(at + 6, velocity.z);
    }

    private static long bits(boolean... values) {
        long bits = 0;
        for (int i = 0; i < values.length; i++) if (values[i]) bits |= 1L << i;
        return bits;
    }

    private static final class GameHost implements RustCore.Host {
        @Override
        public boolean collides(boolean vehicle, double x, double y, double z, double grow) {
            Entity entity = mc.player == null ? null : vehicle ? mc.player.getVehicle() : mc.player;
            if (entity == null || mc.level == null) return false;
            AABB box = entity.getBoundingBox().move(x, y, z).inflate(grow, 0, grow);
            return mc.level.getBlockCollisions(entity, box).iterator().hasNext();
        }

        @Override
        public boolean isBed(int x, int y, int z) {
            return mc.level != null && mc.level.getBlockState(new BlockPos(x, y, z)).getBlock() instanceof BedBlock;
        }

        @Override
        public boolean module(String name, int action) {
            Module module = Modules.get().get(name);
            if (module == null) return false;
            if (action == 1) module.enable();
            else if (action == 2) module.disable();
            return module.isActive();
        }

        @Override
        public void say(String text) {
            MeteorClient.LOG.info("[{}] {}", current == null ? "Rust" : current.title, text);
            if (mc.level == null) return;
            // Written as is: a stray % in the text must not break the message
            if (current != null) current.info("%s", text);
            else ChatUtils.info("%s", text);
        }
    }
}
