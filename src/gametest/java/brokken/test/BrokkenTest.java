package brokken.test;

import brokken.utility.gui.BrokkenModulesScreen;
import com.mojang.datafixers.util.Pair;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.Freecam;
import meteordevelopment.meteorclient.utils.entity.fakeplayer.FakePlayerManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

/** Takes pictures of the real modules for the store page. */
public class BrokkenTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("BrokkenTest");

    private ClientGameTestContext context;
    private TestSingleplayerContext world;

    private interface Scene {
        void run() throws Exception;
    }

    private void scene(String name, Scene scene) {
        LOG.info("STEP {}", name);
        try {
            scene.run();
        } catch (Throwable e) {
            LOG.error("PROBLEM {}", name, e);
        }
        context.runOnClient(mc -> {
            mc.gui.setScreen(null);
            for (Module module : Modules.get().getAll()) {
                if (module.isActive() && !module.name.startsWith("no-telemetry") && !module.name.startsWith("no-chat")) module.toggle();
            }
        });
        context.waitTicks(3);
    }

    private void command(String command) {
        try {
            world.getServer().runCommand(command);
        } catch (Throwable e) {
            LOG.error("PROBLEM command {}: {}", command, e.toString());
        }
    }

    private void on(String name, String... settings) {
        context.runOnClient(mc -> {
            Module module = Modules.get().get(name);
            if (module == null) throw new IllegalStateException("No module " + name);
            for (int i = 0; i < settings.length; i += 2) {
                Setting<?> setting = module.settings.get(settings[i]);
                if (setting == null || !setting.parse(settings[i + 1])) LOG.error("PROBLEM setting {} {} = {}", name, settings[i], settings[i + 1]);
            }
            if (!module.isActive()) module.toggle();
        });
    }

    private void shot(String name) {
        LOG.info("SHOT {}", name);
        context.takeScreenshot(name);
    }

    private int ground(int x, int z) {
        return world.getServer().computeOnServer(server -> {
            server.overworld().getChunk(x >> 4, z >> 4);
            return server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        });
    }

    /** Moves the camera and points it at a place. */
    private void look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - (y + 1.62), dz = tz - z;
        double yaw = Math.toDegrees(Math.atan2(-dx, dz)), pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
        context.waitTicks(10);
        try {
            world.getConnection().waitForChunksRender();
        } catch (Throwable e) {
            LOG.error("PROBLEM chunks {}", e.toString());
        }
        context.waitTicks(10);
    }

    /** Looks at a place from a side. Degrees go around it. */
    private void around(BlockPos at, int distance, int above, double degrees) {
        double x = at.getX() + Math.cos(Math.toRadians(degrees)) * distance, z = at.getZ() + Math.sin(Math.toRadians(degrees)) * distance;
        int y = Math.max(ground((int) x, (int) z), at.getY()) + above;
        look(x, y, z, at.getX(), at.getY() + 3, at.getZ());
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        context.getInput().resizeWindow(2560, 1440);
        context.runOnClient(mc -> {
            mc.options.renderDistance().set(9);
            mc.options.gamma().set(0.6);
            mc.options.fov().set(75);
        });

        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(creator -> {
            creator.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            creator.setSeed(System.getProperty("shots.seed", "brokken"));
            creator.getGameRules().set(GameRules.ADVANCE_TIME, false, null);
            creator.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
            creator.getGameRules().set(GameRules.SPAWN_MOBS, false, null);
        }).create()) {
            this.world = world;
            command("gamerule send_command_feedback false");
            command("effect give @p night_vision 1 0 true");
            command("gamemode spectator @p");

            BlockPos village = world.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                Holder<Structure> kind = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS);
                Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(kind), BlockPos.ZERO, 60, false);
                return found == null ? level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, BlockPos.ZERO) : found.getFirst();
            });
            BlockPos center = new BlockPos(village.getX() + 8, ground(village.getX() + 8, village.getZ() + 8), village.getZ() + 8);
            LOG.info("STEP village at {}", center);

            String[] busy = {"kill-aura", "auto-totem", "velocity", "no-fall", "sprint", "esp", "storage-esp", "fullbright", "nametags", "auto-armor", "crystal-aura", "surround", "elytra-fly", "speed", "step", "auto-eat", "auto-tool", "auto-replenish", "inventory-tweaks", "tracers", "better-tooltips", "zoom", "no-slow", "jesus", "scaffold"};
            for (String time : List.of("12200")) {
                scene("menu " + time, () -> {
                    command("time set " + time);
                    around(center, 46, 10, 60);
                    Hud.get().active = false;
                    context.runOnClient(mc -> {
                        for (String name : busy) {
                            Module module = Modules.get().get(name);
                            if (module == null) LOG.error("PROBLEM no module {}", name);
                            else {
                                module.favorite = List.of("kill-aura", "esp", "elytra-fly", "storage-esp", "auto-totem", "xray").contains(name);
                                if (!module.isActive() && !name.equals("scaffold")) module.toggle();
                            }
                        }
                    });
                    around(center, 46, 10, 60);
                    for (String page : List.of("all", "favorites", "combat", "movement", "render")) {
                        context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
                        context.waitTicks(12);
                        shot("menu_" + time + "_" + page);
                    }
                    for (String name : List.of("kill-aura", "esp")) {
                        context.runOnClient(mc -> mc.gui.setScreen(GuiThemes.get().moduleScreen(Modules.get().get(name))));
                        context.waitTicks(12);
                        shot("settings_" + time + "_" + name);
                    }
                    context.runOnClient(mc -> mc.gui.setScreen(null));
                    Hud.get().active = true;
                    for (int i = 0; i < 2; i++) {
                        around(center, 30, 4, 60 + i * 60);
                        shot("hud_" + time + "_" + i);
                    }
                });
            }
        }
    }

    /** The longest view in a dark cave near a place: where to stand, then where to look. */
    private static double[] cave(ServerLevel level, BlockPos near) {
        double best = 0;
        double[] result = null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = near.getX() - 72; x <= near.getX() + 72; x += 4) {
            for (int z = near.getZ() - 72; z <= near.getZ() + 72; z += 4) {
                for (int y = -50; y < 45; y += 2) {
                    if (!level.getBlockState(pos.set(x, y, z)).isAir() || !level.getBlockState(pos.set(x, y + 1, z)).isAir()) continue;
                    if (level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) < y + 8) continue;
                    for (int turn = 0; turn < 16; turn++) {
                        double dx = Math.cos(turn * Math.PI / 8), dz = Math.sin(turn * Math.PI / 8);
                        double open = 0;
                        for (double spread : new double[]{-0.35, 0, 0.35}) {
                            for (double tilt : new double[]{-0.2, 0, 0.15}) {
                                int far = 0;
                                while (far < 40 && level.getBlockState(pos.set((int) Math.floor(x + (dx - dz * spread) * far), (int) Math.floor(y + 1 + tilt * far), (int) Math.floor(z + (dz + dx * spread) * far))).isAir()) far++;
                                open += Math.min(far, 34);
                            }
                        }
                        if (open > best) {
                            best = open;
                            result = new double[]{x + 0.5, y, z + 0.5, x + dx * 20, y - 1, z + dz * 20};
                        }
                    }
                }
            }
        }
        return result;
    }
}
