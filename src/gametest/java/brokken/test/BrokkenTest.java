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

    /** Everything the base is made of. */
    private static final Set<String> BUILT = Set.of("chest", "barrel", "spruce_planks", "deepslate_tiles", "bookshelf", "enchanting_table", "lantern", "red_carpet", "red_bed", "diamond_block", "gold_block", "emerald_block", "netherite_block", "anvil", "crafting_table", "blast_furnace", "ender_chest", "sea_lantern", "stripped_spruce_log");

    private int hx, hz, dx, dz, low;
    private int baseY;

    private final java.util.Map<Long, Integer> heights = new java.util.HashMap<>();

    /** The earliest step of making a chunk that already has its land. Step names differ between versions. */
    private static net.minecraft.world.level.chunk.status.ChunkStatus landStep() {
        for (String name : new String[]{"NOISE", "TERRAIN", "CARVERS"}) {
            try {
                return (net.minecraft.world.level.chunk.status.ChunkStatus) net.minecraft.world.level.chunk.status.ChunkStatus.class.getField(name).get(null);
            } catch (ReflectiveOperationException e) {
                // try the next one
            }
        }
        LOG.info("STEP chunk steps {}", java.util.Arrays.toString(net.minecraft.world.level.chunk.status.ChunkStatus.class.getFields()));
        return net.minecraft.world.level.chunk.status.ChunkStatus.FULL;
    }

    /** Height of the land. Water counts as very low. */
    private int land(ServerLevel level, int x, int z) {
        return heights.computeIfAbsent(((long) x << 32) ^ (z & 0xffffffffL), key -> {
            var chunk = level.getChunk(x >> 4, z >> 4, landStep(), true);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = 210; y > 50; y--) {
                var block = chunk.getBlockState(pos.set(x, y, z));
                if (block.isAir()) continue;
                return block.getFluidState().isEmpty() ? y + 1 : 0;
            }
            return 0;
        });
    }

    /** Finds a hill: high in the middle, low where the camera stands. */
    private void findHill() {
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        double best = -1e9;
        int[] found = null;
        for (var biome : List.of(Biomes.MEADOW, Biomes.CHERRY_GROVE, Biomes.PLAINS)) {
            BlockPos at = world.getServer().computeOnServer(server -> {
                var pair = server.overworld().findClosestBiome3d(b -> b.is(biome), BlockPos.ZERO, 6400, 32, 64);
                return pair == null ? null : pair.getFirst();
            });
            LOG.info("STEP {} at {}", biome, at);
            if (at == null) continue;
            for (int gx = -240; gx <= 240; gx += 30) {
                int x = at.getX() + gx;
                double before = best;
                double[] row = world.getServer().computeOnServer(server -> {
                    ServerLevel level = server.overworld();
                    double top = before;
                    double[] result = null;
                    for (int gz = -240; gz <= 240; gz += 30) {
                        int z = at.getZ() + gz, h = land(level, x, z);
                        if (h < 86 || h > 170) continue;
                        for (int[] d : sides) {
                            int far = land(level, x + d[0] * 54, z + d[1] * 54);
                            if (far < 66 || h - far < 18) continue;
                            int near = land(level, x + d[0] * 14, z + d[1] * 14);
                            int left = land(level, x + d[1] * 14, z + d[0] * 14), right = land(level, x - d[1] * 14, z - d[0] * 14);
                            int cover = Math.min(near, Math.min(left, right)) - far;
                            if (cover < 15) continue;
                            double score = Math.min(cover, 26) - Math.abs(h - far - 30) * 0.7;
                            if (score > top) {
                                top = score;
                                result = new double[]{x, z, d[0], d[1], far, h, score};
                            }
                        }
                    }
                    return result;
                });
                if (row != null) {
                    best = row[6];
                    found = java.util.Arrays.stream(row).mapToInt(v -> (int) v).toArray();
                }
            }
            LOG.info("STEP hill {}", java.util.Arrays.toString(found));
            if (best > 12) break;
        }
        if (found == null) throw new IllegalStateException("No hill");
        hx = found[0];
        hz = found[1];
        dx = found[2];
        dz = found[3];
        low = found[4];
        baseY = low + 3;
    }

    /** All blocks that are there before anything is built. */
    private JsonObject natural() {
        Set<String> names = world.getServer().computeOnServer(server -> {
            ServerLevel level = server.overworld();
            Set<net.minecraft.world.level.block.Block> blocks = new java.util.HashSet<>();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = hx - 125; x <= hx + 125; x++) {
                for (int z = hz - 125; z <= hz + 125; z++) {
                    for (int y = -64; y < 220; y++) blocks.add(level.getBlockState(pos.set(x, y, z)).getBlock());
                }
            }
            Set<String> result = new TreeSet<>();
            for (var block : blocks) result.add(BuiltInRegistries.BLOCK.getKey(block).toString());
            return result;
        });
        JsonArray list = new JsonArray();
        for (String name : names) if (!BUILT.contains(name.replace("minecraft:", ""))) list.add(name);
        LOG.info("STEP natural {}", list);
        JsonObject settings = new JsonObject();
        settings.add("Natural Blocks", list);
        return settings;
    }

    private void wurst(String name, JsonObject values) {
        context.runOnClient(mc -> {
            WurstModule module = (WurstModule) Modules.get().get(name);
            for (var setting : module.feature.getSettings().values()) {
                if (values.has(setting.getName())) setting.fromJson(values.get(setting.getName()));
            }
        });
        on(name);
    }

    private void off(String name) {
        context.runOnClient(mc -> Modules.get().get(name).toggle());
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        command("fill " + (hx + x1) + " " + (baseY + y1) + " " + (hz + z1) + " " + (hx + x2) + " " + (baseY + y2) + " " + (hz + z2) + " " + block);
    }

    private void put(int x, int y, int z, String block) {
        command("setblock " + (hx + x) + " " + (baseY + y) + " " + (hz + z) + " " + block);
    }

    /** A furnished base inside the hill: a hall with a lookout on top. */
    private void build() {
        fill(-8, 0, -6, 8, 7, 6, "deepslate_tiles");
        fill(-7, 0, -5, 7, 0, 5, "spruce_planks");
        fill(-7, 1, -5, 7, 6, 5, "air");
        fill(-4, 7, -4, 4, 11, 4, "deepslate_tiles");
        fill(-3, 8, -3, 3, 10, 3, "air");
        for (int[] c : new int[][]{{-7, -5}, {7, -5}, {-7, 5}, {7, 5}, {-2, -5}, {2, -5}}) fill(c[0], 1, c[1], c[0], 6, c[1], "stripped_spruce_log");
        fill(-6, 1, -5, -3, 3, -5, "barrel[facing=south]");
        fill(3, 1, -5, 6, 3, -5, "barrel[facing=south]");
        for (int x : new int[]{-6, -4, 3, 5}) {
            put(x, 1, -4, "chest[facing=south,type=right]");
            put(x + 1, 1, -4, "chest[facing=south,type=left]");
        }
        fill(-1, 1, -5, 1, 4, -5, "bookshelf");
        fill(-1, 1, -4, 1, 1, -4, "bookshelf");
        put(0, 1, -2, "enchanting_table");
        fill(-7, 1, -2, -7, 2, 1, "blast_furnace[facing=east,lit=true]");
        put(-7, 1, 2, "crafting_table");
        put(-7, 1, 3, "anvil[facing=north]");
        for (int z : new int[]{-2, 0}) {
            put(7, 1, z, "chest[facing=west,type=right]");
            put(7, 1, z + 1, "chest[facing=west,type=left]");
        }
        fill(7, 3, -2, 7, 3, 1, "barrel[facing=west]");
        put(7, 1, 3, "ender_chest[facing=west]");
        fill(4, 1, 0, 5, 1, 1, "diamond_block");
        put(4, 2, 0, "netherite_block");
        put(5, 2, 0, "diamond_block");
        put(5, 1, 2, "gold_block");
        put(4, 1, 2, "emerald_block");
        fill(-1, 1, -1, 1, 1, 4, "red_carpet");
        put(-5, 1, 4, "red_bed[part=foot,facing=west]");
        put(-6, 1, 4, "red_bed[part=head,facing=west]");
        for (int[] c : new int[][]{{-4, -2}, {4, -2}, {-4, 2}, {4, 2}, {0, 1}}) put(c[0], 6, c[1], "lantern[hanging=true]");
        for (int[] c : new int[][]{{-3, 0}, {3, 0}}) put(c[0], 0, c[1], "sea_lantern");
        String[] metal = {"netherite", "diamond"};
        for (int i = 0; i < 2; i++) {
            command("summon armor_stand " + (hx + (i == 0 ? -2.5 : 3.5)) + " " + (baseY + 1) + " " + (hz - 1.5) + " {Rotation:[0f,0f],ShowArms:1b,NoBasePlate:1b,equipment:{head:{id:\"minecraft:" + metal[i] + "_helmet\"},chest:{id:\"minecraft:" + metal[i] + "_chestplate\"},legs:{id:\"minecraft:" + metal[i] + "_leggings\"},feet:{id:\"minecraft:" + metal[i] + "_boots\"},mainhand:{id:\"minecraft:" + metal[i] + "_sword\"}}}");
        }
        context.waitTicks(20);
    }

    /** A long mining tunnel under the hill with side tunnels, like players dig. */
    private void dig() {
        int y = -10;
        if (dx != 0) fill(-45, y - 1, -20, 45, y + 3, 20, "stone");
        else fill(-20, y - 1, -45, 20, y + 3, 45, "stone");
        tunnel(-44, 0, 44, 0, y);
        for (int i = -42; i <= 42; i += 6) tunnel(i, -18, i, 18, y);
        context.waitTicks(20);
    }

    private void tunnel(int a1, int b1, int a2, int b2, int y) {
        if (dx != 0) fill(a1, y, b1, a2, y + 1, b2, "air");
        else fill(b1, y, a1, b2, y + 1, a2, "air");
    }

    /** The camera on the low side of the hill. Side moves it left or right. */
    private void face(int distance, double above, int side, double lookUp) {
        double x = hx + dx * distance + dz * side, z = hz + dz * distance + dx * side;
        double y = Math.max(ground((int) x, (int) z), low) + above;
        look(x, y, z, hx, baseY + lookUp, hz);
    }

    private void camera(double x, double y, double z, double tx, double ty, double tz) {
        context.runOnClient(mc -> {
            Freecam freecam = Modules.get().get(Freecam.class);
            freecam.pos.set(x, y, z);
            freecam.prevPos.set(x, y, z);
            double ax = tx - x, ay = ty - y, az = tz - z;
            freecam.yaw = freecam.lastYaw = (float) Math.toDegrees(Math.atan2(-ax, az));
            freecam.pitch = freecam.lastPitch = (float) -Math.toDegrees(Math.atan2(ay, Math.sqrt(ax * ax + az * az)));
        });
        context.waitTicks(30);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        context.getInput().resizeWindow(1080, 1920);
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
            command("time set 1500");
            findHill();

            scene("hill", () -> {
                face(54, 5, 0, 8);
                JsonObject natural = natural();
                build();
                int[][] views = {{52, 34, 0}, {36, 24, 0}, {40, 22, -10}, {30, 14, -6}};
                for (int i = 0; i < views.length; i++) {
                    face(views[i][0], views[i][1], views[i][2], 8);
                    context.waitTicks(40);
                    shot("hill_" + i + "_off");
                    wurst("base-finder", natural);
                    context.waitTicks(210);
                    shot("hill_" + i + "_on");
                    off("base-finder");
                    if (i > 9) {
                        wurst("base-finder", JsonParser.parseString("{\"Natural Blocks\":\"default\"}").getAsJsonObject());
                        context.waitTicks(210);
                        shot("hill_default");
                        off("base-finder");
                    }
                }
            });

            scene("tunnels", () -> {
                face(54, 5, 0, 8);
                JsonObject natural = natural();
                build();
                dig();
                int[][] views = {{52, 34, 0}, {46, 40, 26}, {58, 24, -16}};
                for (int i = 0; i < views.length; i++) {
                    face(views[i][0], views[i][1], views[i][2], -6);
                    shot("tunnel_" + i + "_off");
                    on("tunnel-esp", "height", "2");
                    context.waitTicks(60);
                    shot("tunnel_" + i + "_on");
                    wurst("base-finder", natural);
                    context.waitTicks(210);
                    shot("tunnel_" + i + "_both");
                    off("base-finder");
                    off("tunnel-esp");
                }
            });

            scene("freecam", () -> {
                face(54, 5, 0, 8);
                build();
                command("gamerule show_advancement_messages false");
                command("gamerule announce_advancements false");
                command("gamemode creative @p");
                for (String slot : List.of("head:helmet", "chest:chestplate", "legs:leggings", "feet:boots")) {
                    String[] part = slot.split(":");
                    command("item replace entity @p armor." + part[0] + " with netherite_" + part[1]);
                }
                command("item replace entity @p weapon.mainhand with netherite_pickaxe");
                double[][] spots = {{34, 0}, {28, -4}, {40, 4}};
                for (int i = 0; i < spots.length; i++) {
                    double px = hx + dx * spots[i][0] + dz * spots[i][1] + 0.5, pz = hz + dz * spots[i][0] + dx * spots[i][1] + 0.5;
                    double py = ground((int) Math.floor(px), (int) Math.floor(pz));
                    look(px, py, pz, hx, baseY + 8, hz);
                    context.waitTicks(i == 0 ? 280 : 20);
                    on("freecam");
                    camera(px + dx * 6 + dz * 1.6, py + 3.4, pz + dz * 6 + dx * 1.6, hx, baseY + 9, hz);
                    shot("cam_out_" + i + "_a");
                    camera(px + dx * 9 - dz * 2, py + 7, pz + dz * 9 - dx * 2, hx, baseY + 5, hz);
                    shot("cam_out_" + i + "_b");
                    if (i < spots.length - 1) off("freecam");
                }
                context.runOnClient(mc -> mc.options.fov().set(90));
                double[][] inside = {{6, 3.6, 4.6, -3, 1.2, -4}, {-6, 3.8, 3, 4, 1, -4}, {0.5, 3.4, 5.2, 0.5, 1.8, -5}, {-5.5, 4.4, 4.5, 5, 0.6, -1}};
                for (int i = 0; i < inside.length; i++) {
                    double[] v = inside[i];
                    camera(hx + v[0], baseY + v[1], hz + v[2], hx + v[3], baseY + v[4], hz + v[5]);
                    context.waitTicks(40);
                    shot("cam_in_" + i);
                }
                context.runOnClient(mc -> mc.options.fov().set(75));
            });

            scene("chunks", () -> {
                int cx = hx + 1200, cz = hz + 400;
                for (int i = 0; i < 40 && ground(cx, cz) < 68; i++) cx += 200;
                int g = ground(cx, cz);
                context.runOnClient(mc -> mc.options.renderDistance().set(5));
                look(cx, g + 60, cz, cx + 60, g, cz);
                context.waitTicks(300);
                command("tp @p " + (cx + 3000) + " 160 " + cz);
                context.waitTicks(400);
                context.runOnClient(mc -> mc.options.renderDistance().set(15));
                wurst("new-chunks", JsonParser.parseString("{\"Altitude\":" + Math.min(g + 6, 320) + ",\"Opacity\":0.5,\"Style\":\"Square\"}").getAsJsonObject());
                double[][] views = {{-70, 75, 0}, {-30, 110, 0}, {-90, 55, 40}};
                for (int i = 0; i < views.length; i++) {
                    double[] v = views[i];
                    look(cx + v[0], g + v[1], cz + v[2], cx + 60, g, cz);
                    context.waitTicks(i == 0 ? 900 : 200);
                    shot("chunks_" + i);
                }
            });
        }
    }
}
