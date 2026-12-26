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
            mc.options.renderDistance().set(14);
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

            scene("village", () -> {
                command("time set 12200");
                for (int i = 0; i < 6; i++) {
                    around(center, 46, 10, i * 60);
                    shot("village_" + i);
                }
            });

            scene("cherry", () -> {
                BlockPos cherry = world.getServer().computeOnServer(server -> {
                    var found = server.overworld().findClosestBiome3d(biome -> biome.is(Biomes.CHERRY_GROVE), BlockPos.ZERO, 6400, 32, 64);
                    return found == null ? null : found.getFirst();
                });
                LOG.info("STEP cherry at {}", cherry);
                if (cherry == null) return;
                BlockPos at = new BlockPos(cherry.getX(), ground(cherry.getX(), cherry.getZ()), cherry.getZ());
                command("time set 12200");
                for (int i = 0; i < 4; i++) {
                    around(at, 40, 12, i * 90);
                    shot("cherry_" + i);
                }
            });

            scene("mobs", () -> {
                command("time set 18000");
                around(center, 30, 6, 0);
                String[] mobs = {"zombie", "skeleton", "creeper", "spider", "enderman", "witch", "zombie", "skeleton", "creeper", "husk", "pillager", "zombie", "cow", "sheep", "pig", "horse"};
                java.util.Random random = new java.util.Random(7);
                for (int i = 0; i < 34; i++) {
                    int x = center.getX() + random.nextInt(57) - 28, z = center.getZ() + random.nextInt(57) - 28;
                    command("summon " + mobs[i % mobs.length] + " " + x + " " + ground(x, z) + " " + z + " {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[" + random.nextInt(360) + "f,0f]}");
                }
                String kinds = "zombie,skeleton,creeper,spider,enderman,witch,husk,pillager,cow,sheep,pig,horse,villager,iron_golem,cat";
                on("esp", "entities", kinds, "mode", "Shader");
                on("fullbright", "mode", "Gamma");
                for (int i = 0; i < 6; i++) {
                    around(center, 34, 9, i * 60);
                    shot("esp_shader_" + i);
                }
                on("tracers", "entities", kinds);
                for (int i = 0; i < 3; i++) {
                    around(center, 34, 9, i * 120);
                    shot("esp_tracers_" + i);
                }
                on("esp", "mode", "Box");
                around(center, 34, 9, 0);
                shot("esp_box_0");
                around(center, 34, 9, 180);
                shot("esp_box_1");
            });
            command("kill @e[type=!player,type=!villager,type=!iron_golem]");

            scene("storage", () -> {
                command("time set 13200");
                around(center, 30, 6, 0);
                String[] blocks = {"chest", "chest", "barrel", "ender_chest", "chest", "purple_shulker_box", "trapped_chest", "furnace", "chest", "barrel"};
                java.util.Random random = new java.util.Random(11);
                for (int i = 0; i < 60; i++) {
                    int x = center.getX() + random.nextInt(61) - 30, z = center.getZ() + random.nextInt(61) - 30;
                    int y = ground(x, z) - 4 - random.nextInt(22);
                    command("setblock " + x + " " + y + " " + z + " " + blocks[i % blocks.length]);
                }
                on("storage-esp", "mode", "Box", "shape-mode", "Both");
                for (int i = 0; i < 4; i++) {
                    around(center, 34, 20, 30 + i * 90);
                    shot("storage_box_" + i);
                }
                on("storage-esp", "mode", "Shader");
                for (int i = 0; i < 4; i++) {
                    around(center, 34, 20, 30 + i * 90);
                    shot("storage_shader_" + i);
                }
            });

            scene("xray", () -> {
                command("time set 6000");
                on("xray");
                context.waitTicks(40);
                for (int i = 0; i < 4; i++) {
                    double angle = Math.toRadians(i * 90 + 20);
                    look(center.getX(), i % 2 == 0 ? -30 : 20, center.getZ(), center.getX() + Math.cos(angle) * 40, i % 2 == 0 ? -58 : -10, center.getZ() + Math.sin(angle) * 40);
                    context.waitTicks(60);
                    shot("xray_" + i);
                }
            });

            scene("cave", () -> {
                command("time set 18000");
                double[] spot = world.getServer().computeOnServer(server -> cave(server.overworld(), center));
                LOG.info("STEP cave {}", java.util.Arrays.toString(spot));
                if (spot == null) return;
                look(spot[0], spot[1], spot[2], spot[3], spot[4], spot[5]);
                context.waitTicks(40);
                shot("cave_dark");
                on("fullbright", "mode", "Gamma");
                context.waitTicks(40);
                shot("cave_bright");
            });

            scene("night", () -> {
                command("time set 18000");
                for (int i = 0; i < 3; i++) {
                    around(center, 46, 10, i * 60);
                    shot("night_dark_" + i);
                    on("fullbright", "mode", "Gamma");
                    context.waitTicks(20);
                    shot("night_bright_" + i);
                    context.runOnClient(mc -> Modules.get().get("fullbright").toggle());
                }
            });

            scene("players", () -> {
                command("time set 12000");
                command("gamemode creative @p");
                for (String slot : List.of("head:helmet", "chest:chestplate", "legs:leggings", "feet:boots")) {
                    String[] part = slot.split(":");
                    command("item replace entity @p armor." + part[0] + " with netherite_" + part[1] + "[enchantments={protection:4,unbreaking:3}]");
                }
                command("item replace entity @p weapon.mainhand with netherite_sword[enchantments={sharpness:5,fire_aspect:2}]");
                command("item replace entity @p weapon.offhand with totem_of_undying");
                context.runOnClient(mc -> mc.player.getAbilities().flying = true);
                String[] names = {"Enemy1", "Enemy2", "Enemy3"};
                for (int i = 0; i < names.length; i++) {
                    String name = names[i];
                    int x = center.getX() + 12 - i * 9, z = center.getZ() + i * 6 - 5;
                    look(x, ground(x, z), z, center.getX() + 30, ground(x, z) + 1.6, center.getZ());
                    context.runOnClient(mc -> FakePlayerManager.add(name, 20, true));
                }
                on("nametags", "entities", "player", "scale", "1.6");
                on("esp", "entities", "player", "mode", "Shader");
                for (int i = 0; i < 4; i++) {
                    around(center, 24, 3, -30 + i * 20);
                    shot("players_" + i);
                }
                on("chams", "entities", "player");
                around(center, 24, 3, 0);
                shot("players_chams");
                context.runOnClient(mc -> FakePlayerManager.clear());
            });

            scene("bow", () -> {
                command("time set 12200");
                command("item replace entity @p weapon.mainhand with bow");
                command("give @p arrow 64");
                on("trajectories");
                around(center, 40, 6, 120);
                context.runOnClient(mc -> mc.options.keyUse.setDown(true));
                context.waitTicks(30);
                shot("bow");
                context.runOnClient(mc -> mc.options.keyUse.setDown(false));
                command("item replace entity @p weapon.mainhand with netherite_sword");
            });

            scene("freecam", () -> {
                command("time set 12200");
                int x = center.getX() + 20, z = center.getZ();
                look(x, ground(x, z), z, center.getX(), center.getY() + 2, center.getZ());
                on("freecam");
                context.runOnClient(mc -> {
                    Freecam freecam = Modules.get().get(Freecam.class);
                    double fx = x + 5, fy = mc.player.getY() + 4.5, fz = z + 5;
                    freecam.pos.set(fx, fy, fz);
                    freecam.prevPos.set(fx, fy, fz);
                    double dx = x - 4 - fx, dy = mc.player.getY() + 1 - fy, dz = z - 4 - fz;
                    freecam.yaw = freecam.lastYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    freecam.pitch = freecam.lastPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                });
                context.waitTicks(10);
                shot("freecam");
            });

            String[] busy = {"kill-aura", "auto-totem", "velocity", "no-fall", "sprint", "esp", "storage-esp", "fullbright", "nametags", "auto-armor", "crystal-aura", "surround", "elytra-fly", "speed", "step", "auto-eat", "auto-tool", "auto-replenish", "inventory-tweaks", "tracers", "better-tooltips", "zoom", "no-slow", "jesus", "scaffold"};
            for (String time : List.of("12200", "18000")) {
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
                    for (String page : List.of("all", "favorites", "combat", "movement", "render", "player", "world", "misc", "fun")) {
                        context.runOnClient(mc -> mc.gui.setScreen(new BrokkenModulesScreen(GuiThemes.get(), page)));
                        context.waitTicks(20);
                        shot("menu_" + time + "_" + page);
                    }
                    for (String name : List.of("kill-aura", "esp", "elytra-fly", "crystal-aura", "storage-esp", "xray", "flight")) {
                        context.runOnClient(mc -> mc.gui.setScreen(GuiThemes.get().moduleScreen(Modules.get().get(name))));
                        context.waitTicks(20);
                        shot("settings_" + time + "_" + name);
                    }
                    for (Tab tab : Tabs.get()) {
                        context.runOnClient(mc -> tab.openScreen(GuiThemes.get()));
                        context.waitTicks(20);
                        shot("tab_" + time + "_" + tab.name.toLowerCase(Locale.ROOT));
                    }
                    context.runOnClient(mc -> mc.gui.setScreen(null));
                    Hud.get().active = true;
                    for (int i = 0; i < 3; i++) {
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
