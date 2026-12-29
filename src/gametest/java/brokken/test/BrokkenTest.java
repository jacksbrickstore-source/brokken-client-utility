package brokken.test;

import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.Freecam;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import brokken.utility.WurstModule;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Takes pictures of the real modules for the store page. */
public class BrokkenTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("BrokkenTest");

    private ClientGameTestContext context;
    private TestSingleplayerContext world;
    private int moved;

    private interface Scene {
        void run() throws Exception;
    }

    private void scene(String name, Scene scene) {
        if (!List.of(System.getenv("SHOTS").split(",")).contains(name)) return;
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
        context.waitTicks(moved++ == 0 ? 200 : 50);
    }

    private void off(String name) {
        context.runOnClient(mc -> Modules.get().get(name).toggle());
    }

    private int ox, oy, oz;

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        command("fill " + (ox + x1) + " " + (oy + y1) + " " + (oz + z1) + " " + (ox + x2) + " " + (oy + y2) + " " + (oz + z2) + " " + block);
    }

    private void put(int x, int y, int z, String block) {
        command("setblock " + (ox + x) + " " + (oy + y) + " " + (oz + z) + " " + block);
    }

    /** Camera and target, both counted from the middle of the scene. */
    private void view(double x, double y, double z, double tx, double ty, double tz) {
        look(ox + x + 0.5, oy + y, oz + z + 0.5, ox + tx + 0.5, oy + ty, oz + tz + 0.5);
    }

    private void present(int x, int z, int r, int h, String paper, String ribbon) {
        fill(x - r, 0, z - r, x + r, h - 1, z + r, paper);
        fill(x, 0, z - r, x, h - 1, z + r, ribbon);
        fill(x - r, 0, z, x + r, h - 1, z, ribbon);
        fill(x - r - (r > 1 ? 1 : 0), h, z - r - (r > 1 ? 1 : 0), x + r + (r > 1 ? 1 : 0), h, z + r + (r > 1 ? 1 : 0), paper);
        fill(x, h, z - r - (r > 1 ? 1 : 0), x, h, z + r + (r > 1 ? 1 : 0), ribbon);
        fill(x - r - (r > 1 ? 1 : 0), h, z, x + r + (r > 1 ? 1 : 0), h, z, ribbon);
        if (r > 1) {
            for (int s : new int[]{-1, 1}) {
                put(x + s, h + 1, z, ribbon);
                put(x + 2 * s, h + 2, z, ribbon);
                put(x + s, h + 3, z, ribbon);
            }
            put(x, h + 1, z, ribbon);
            put(x, h + 2, z, ribbon);
        } else {
            put(x, h + 1, z, ribbon);
        }
    }

    private void cabin(int x, int z) {
        fill(x - 4, 0, z - 4, x + 4, 4, z + 4, "spruce_planks");
        fill(x - 3, 0, z - 3, x + 3, 4, z + 3, "air");
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) fill(x + c[0], 0, z + c[1], x + c[0], 4, z + c[1], "stripped_spruce_log");
        fill(x - 2, 2, z + 4, x - 2, 3, z + 4, "yellow_stained_glass");
        fill(x + 2, 2, z + 4, x + 2, 3, z + 4, "yellow_stained_glass");
        fill(x, 0, z + 4, x, 1, z + 4, "red_wool");
        for (int i = 0; i <= 5; i++) {
            fill(x - 5 + i, 5 + i, z - 5, x + 5 - i, 5 + i, z + 5, "dark_oak_planks");
            fill(x - 5 + i, 6 + i, z - 5, x + 5 - i, 6 + i, z + 5, "snow_block");
        }
        fill(x - 1, 2, z - 1, x + 1, 2, z + 1, "glowstone");
        fill(x - 2, 0, z - 3, x - 1, 0, z - 3, "chest[facing=south]");
    }

    /** A snowy square with a Christmas tree, presents and two cabins. */
    private void village() {
        BlockPos at = world.getServer().computeOnServer(server -> {
            var pair = server.overworld().findClosestBiome3d(b -> b.is(Biomes.SNOWY_PLAINS), BlockPos.ZERO, 6400, 32, 64);
            return pair == null ? BlockPos.ZERO : pair.getFirst();
        });
        ox = at.getX() + 60;
        oz = at.getZ() + 60;
        look(ox, 120, oz + 30, ox, 90, oz);
        oy = Math.max(ground(ox, oz), 66);
        LOG.info("STEP village {} {} {}", ox, oy, oz);
        for (int y = 0; y < 40; y += 8) fill(-31, y, -31, 31, y + 7, 31, "air");
        fill(-31, -4, -31, 31, -2, 31, "dirt");
        fill(-31, -1, -31, 31, -1, 31, "snow_block");
        // the tree
        java.util.Random random = new java.util.Random(7);
        int tz = -11;
        fill(0, 0, tz, 0, 20, tz, "spruce_log");
        String[] lights = {"shroomlight", "sea_lantern", "redstone_lamp[lit=true]", "glowstone", "verdant_froglight", "pearlescent_froglight"};
        String[] balls = {"red_concrete", "gold_block", "light_blue_concrete", "magenta_concrete"};
        for (int y = 2; y <= 21; y++) {
            int tier = (y - 2) / 5, step = (y - 2) % 5;
            double r = Math.max(0.6, 8.2 - tier * 1.9 - step * 0.95);
            int n = (int) Math.ceil(r);
            for (int x = -n; x <= n; x++) {
                int depth = -1;
                for (int z = 0; z <= n; z++) if (x * x + z * z <= r * r + 0.4) depth = z;
                if (depth < 0) continue;
                fill(x, y, tz - depth, x, y, tz + depth, "spruce_leaves[persistent=true]");
                double pick = random.nextDouble();
                if (pick < 0.24) put(x, y, tz + depth, lights[random.nextInt(lights.length)]);
                else if (pick < 0.36) put(x, y, tz + depth, balls[random.nextInt(balls.length)]);
            }
        }
        String[] star = {"0001000", "0011100", "1111111", "0111110", "0111110", "0110110", "1100011"};
        for (int row = 0; row < 7; row++) for (int col = 0; col < 7; col++) if (star[row].charAt(col) == '1') put(col - 3, 28 - row, tz, "glowstone");
        cabin(-19, -15);
        cabin(19, -15);
        // small presents under the tree
        present(-7, -2, 1, 2, "blue_wool", "white_wool");
        present(8, -3, 1, 2, "lime_wool", "red_wool");
        present(-11, -4, 1, 1, "white_wool", "red_wool");
        present(11, 0, 1, 1, "orange_wool", "white_wool");
        // lamps along the path
        for (int side : new int[]{-13, 13}) {
            for (int z = 2; z <= 26; z += 8) {
                fill(side, 0, z, side, 2, z, "spruce_fence");
                put(side, 3, z, "lantern");
            }
        }
        fill(-3, -1, 5, 3, -1, 31, "red_wool");
        fill(-3, -1, 5, -3, -1, 31, "white_wool");
        fill(3, -1, 5, 3, -1, 31, "white_wool");
        for (int x = -16; x <= 16; x += 4) for (int y : new int[]{2, 6}) for (int z : new int[]{7, 13}) put(x, y, z, "light[level=15]");
        for (int i = 0; i < 26; i++) {
            int x = -22 + random.nextInt(45), z = 6 + random.nextInt(22);
            if (Math.abs(x) > 5) put(x, 0, z, "snow[layers=" + (1 + random.nextInt(3)) + "]");
        }
        // snowmen
        for (int x : new int[]{-9, 9}) {
            fill(x - 1, 0, 9, x + 1, 1, 11, "snow_block");
            put(x, 2, 10, "snow_block");
            put(x, 3, 10, "carved_pumpkin[facing=south]");
        }
        context.waitTicks(30);
    }

    private void bigPresent() {
        present(0, 1, 3, 5, "red_concrete", "gold_block");
        put(0, 1, 1, "chest[facing=south]");
        put(1, 1, 1, "ender_chest[facing=south]");
        put(-1, 1, 1, "chest[facing=south]");
    }

    private void fireworks(int count, int seed, double low, double high) {
        java.util.Random random = new java.util.Random(seed);
        int[][] colors = {{16711680, 16766720}, {9924863, 16777215}, {65407, 16777215}, {16766720, 16777215}, {3381759, 9924863}, {16737996, 16766720}};
        String[] shapes = {"large_ball", "star", "burst", "large_ball"};
        for (int i = 0; i < count; i++) {
            int[] c = colors[i % colors.length];
            double x = ox - 17 + 34.0 * (i + 0.5) / count + random.nextDouble() * 4 - 2, y = oy + low + random.nextDouble() * (high - low), z = oz - 26 - random.nextInt(14);
            command(String.format(Locale.ROOT, "summon firework_rocket %.1f %.1f %.1f {LifeTime:0,Life:0,FireworksItem:{id:\"minecraft:firework_rocket\",count:1,components:{\"minecraft:fireworks\":{flight_duration:1b,explosions:[{shape:\"%s\",colors:[I;%d,%d],fade_colors:[I;%d],has_twinkle:0b,has_trail:1b},{shape:\"large_ball\",colors:[I;%d],has_trail:1b,has_twinkle:0b}]}}}}", x, y, z, shapes[i % shapes.length], c[0], c[1], c[1], c[0]));
        }
    }

    private void number(int year, int x0, int y0, int z) {
        String[][] font = {{"111", "101", "101", "101", "111"}, {"010", "110", "010", "010", "111"}, {"111", "001", "111", "100", "111"}, {"111", "001", "111", "001", "111"}, {"101", "101", "111", "001", "001"}, {"111", "100", "111", "001", "111"}, {"111", "100", "111", "101", "111"}, {"111", "001", "001", "001", "001"}, {"111", "101", "111", "101", "111"}, {"111", "101", "111", "001", "111"}};
        String text = Integer.toString(year);
        for (int d = 0; d < text.length(); d++) {
            String[] glyph = font[text.charAt(d) - '0'];
            for (int row = 0; row < 5; row++) {
                for (int col = 0; col < 3; col++) {
                    if (glyph[row].charAt(col) == '1') {
                        int x = x0 + d * 8 + col * 2, y = y0 + (4 - row) * 2;
                        fill(x, y, z, x + 1, y + 1, z, "glowstone");
                    }
                }
            }
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        context.getInput().resizeWindow(1080, 1920);
        context.runOnClient(mc -> {
            mc.options.renderDistance().set(8);
            mc.options.gamma().set(0.35);
            mc.options.fov().set(70);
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
            command("gamerule show_advancement_messages false");
            command("gamerule max_block_modifications 200000");
            command("gamemode spectator @p");
            command("time set 13000");
            village();

            scene("present", () -> {
                bigPresent();
                context.waitTicks(60);
                view(0, 3.5, 30, 0, 9, -8);
                shot("wide_0");
                view(5, 2.2, 21, 0, 7, -6);
                shot("wide_1");
                view(-5, 1.6, 14, 0, 4.2, 0);
                shot("close_0");
                view(4, 5, 12, 0, 3.6, 0);
                shot("close_1");
                view(0, 2, 11, 0, 4.4, 0);
                shot("close_2");
                // the lid comes off and light shines out
                fill(-5, 5, -4, 5, 10, 6, "air");
                fill(-2, 2, -1, 2, 4, 3, "air");
                fill(-2, 1, -1, 2, 1, 3, "glowstone");
                fill(-2, 2, 0, -1, 4, 1, "purple_concrete");
                fill(1, 2, 0, 2, 4, 1, "lime_concrete");
                view(5, 9, 13, 0, 3.4, 0);
                shot("open_0");
                view(0, 7.5, 14, 0, 4, 0);
                shot("open_1");
                // the two mods
                fill(-5, 0, -4, 5, 10, 6, "air");
                present(-4, 1, 2, 4, "purple_concrete", "white_concrete");
                present(4, 1, 2, 4, "lime_concrete", "black_concrete");
                view(0, 4.5, 19, 0, 5.5, 0);
                shot("two_0");
                view(0, 3, 17, 0, 6.5, 0);
                shot("two_1");
                view(-6, 2, 12, -4, 4, 0);
                shot("two_studio");
                view(6, 2, 12, 4, 4, 0);
                shot("two_client");
            });

            scene("power", () -> {
                bigPresent();
                context.waitTicks(60);
                int[][] eyes = {{4, 5, 12}, {-5, 2, 14}, {0, 12, 26}};
                for (int i = 0; i < eyes.length; i++) {
                    view(eyes[i][0], eyes[i][1], eyes[i][2], 0, i == 2 ? 3 : 3.6, i == 2 ? -6 : 0);
                    shot("chest_" + i + "_off");
                    on("storage-esp", "mode", "Box", "shape-mode", "Both");
                    context.waitTicks(20);
                    shot("chest_" + i + "_on");
                    off("storage-esp");
                }
                command("time set 6000");
                on("xray");
                context.waitTicks(80);
                view(0, 6, 20, 0, -30, -10);
                context.waitTicks(80);
                shot("xray_0");
                command("tp @p " + ox + " -20 " + oz + " 30 35");
                context.waitTicks(120);
                shot("xray_1");
                command("tp @p " + ox + " -45 " + (oz + 20) + " 200 10");
                context.waitTicks(80);
                shot("xray_2");
                off("xray");
            });

            scene("fight", () -> {
                present(0, 1, 3, 5, "red_concrete", "gold_block");
                command("gamemode creative @p");
                command("item replace entity @p weapon.mainhand with netherite_sword[enchantments={sharpness:5}]");
                command("item replace entity @p weapon.offhand with totem_of_undying");
                int n = 0;
                for (int[] c : new int[][]{{-2, 14}, {0, 13}, {2, 14}, {-4, 11}, {4, 11}, {-1, 10}, {2, 10}}) {
                    command("summon zombie " + (ox + c[0] + 0.5) + " " + oy + " " + (oz + c[1] + 0.5) + " {Silent:1b,PersistenceRequired:1b,NoAI:" + (n++ < 3 ? 0 : 1) + "b,Rotation:[0f,0f],attributes:[{id:\"minecraft:max_health\",base:900},{id:\"minecraft:movement_speed\",base:0},{id:\"minecraft:knockback_resistance\",base:1}],Health:900f,equipment:{head:{id:\"minecraft:leather_helmet\",count:1,components:{\"minecraft:dyed_color\":13369344}},chest:{id:\"minecraft:leather_chestplate\",count:1,components:{\"minecraft:dyed_color\":13369344}}}}");
                }
                view(0, 0, 16.8, 0, 1.0, 12);
                context.waitTicks(260);
                shot("fight_off");
                on("kill-aura", "entities", "zombie", "attack-when-holding", "All", "max-targets", "3", "rotate", "None");
                for (int i = 0; i < 10; i++) {
                    context.waitTicks(7);
                    shot("fight_" + i);
                }
                off("kill-aura");
            });

            scene("year", () -> {
                fill(-5, 0, -4, 5, 10, 6, "air");
                number(2027, -15, 31, -20);
                command("time set 18000");
                context.waitTicks(60);
                double[][] eyes = {{0, 2, 31, 0, 19, -14}, {0, 1.5, 26, 0, 24, -16}, {6, 2, 29, 0, 20, -14}};
                for (int i = 0; i < eyes.length; i++) {
                    double[] e = eyes[i];
                    view(e[0], e[1], e[2], e[3], e[4], e[5]);
                    shot("year_" + i + "_plain");
                    for (int j = 0; j < 3; j++) {
                        fireworks(7, 10 * i + j, 30, 58);
                        context.waitTicks(7);
                        fireworks(6, 100 + 10 * i + j, 28, 60);
                        context.waitTicks(6 + j * 2);
                        shot("year_" + i + "_" + j);
                        context.waitTicks(30);
                    }
                }
                present(0, 1, 3, 5, "red_concrete", "gold_block");
                view(0, 1.5, 28, 0, 16, -10);
                fireworks(7, 50, 30, 58);
                context.waitTicks(7);
                fireworks(6, 51, 28, 60);
                context.waitTicks(7);
                shot("year_present");
            });
        }
    }
}
