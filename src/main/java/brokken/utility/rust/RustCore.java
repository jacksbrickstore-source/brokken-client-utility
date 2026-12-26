/*
 * Brokken Client Utility, built on Meteor Client and Wurst Client.
 * Licensed under the GNU General Public License v3.0. See LICENSE.
 */
package brokken.utility.rust;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Loads the Rust library and calls it. Knows nothing about Minecraft, so it can be tested on its own.
 * The other half is rust/src/ffi.rs. Keep the two in step.
 */
public final class RustCore {
    private static final int ABI = 1;

    public static final int ENABLE = 0, DISABLE = 1, BEFORE_TICK = 2, AFTER_TICK = 3;

    // Every field is 8 bytes, so a field's place is its number times 8
    public static final int BODY_FIELDS = 7, STATE_FIELDS = 6 + BODY_FIELDS * 2, CHANGE_FIELDS = 8;
    public static final int PLAYER = 6, VEHICLE = PLAYER + BODY_FIELDS;

    /** What Rust may ask while a module runs. */
    public interface Host {
        boolean collides(boolean vehicle, double x, double y, double z, double grow);

        boolean isBed(int x, int y, int z);

        /** action: 0 asks, 1 turns on, 2 turns off. */
        boolean module(String name, int action);

        void say(String text);
    }

    private final MethodHandle run;
    private final String modules;
    private final MemorySegment state, values, host, changes;

    private RustCore(Path library, Host host) throws Throwable {
        // The library stays loaded until the game closes
        Arena forever = Arena.global();
        Linker linker = Linker.nativeLinker();
        SymbolLookup symbols = SymbolLookup.libraryLookup(library, forever);

        MethodHandle abi = linker.downcallHandle(symbols.findOrThrow("brokken_abi"), FunctionDescriptor.of(JAVA_INT));
        int version = (int) abi.invokeExact();
        if (version != ABI) throw new IllegalStateException("The Rust library is version " + version + ", expected " + ABI);

        MethodHandle describe = linker.downcallHandle(symbols.findOrThrow("brokken_describe"), FunctionDescriptor.of(ADDRESS, ADDRESS));
        MemorySegment length = forever.allocate(JAVA_LONG);
        MemorySegment text = (MemorySegment) describe.invokeExact(length);
        modules = text(text, length.get(JAVA_LONG, 0));

        run = linker.downcallHandle(symbols.findOrThrow("brokken_run"), FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS));

        state = forever.allocate(STATE_FIELDS * 8L, 8);
        values = forever.allocate(64 * 8L, 8);
        changes = forever.allocate(CHANGE_FIELDS * 8L, 8);

        Calls calls = new Calls(host);
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        this.host = forever.allocate(ADDRESS, 4);
        this.host.setAtIndex(ADDRESS, 0, linker.upcallStub(
            lookup.bind(calls, "collides", MethodType.methodType(int.class, int.class, double.class, double.class, double.class, double.class)),
            FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE), forever));
        this.host.setAtIndex(ADDRESS, 1, linker.upcallStub(
            lookup.bind(calls, "isBed", MethodType.methodType(int.class, int.class, int.class, int.class)),
            FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT), forever));
        this.host.setAtIndex(ADDRESS, 2, linker.upcallStub(
            lookup.bind(calls, "module", MethodType.methodType(int.class, MemorySegment.class, long.class, int.class)),
            FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG, JAVA_INT), forever));
        this.host.setAtIndex(ADDRESS, 3, linker.upcallStub(
            lookup.bind(calls, "say", MethodType.methodType(void.class, MemorySegment.class, long.class)),
            FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG), forever));
    }

    public static RustCore load(Path library, Host host) {
        try {
            return new RustCore(library, host);
        } catch (Throwable e) {
            throw new IllegalStateException("Could not load " + library, e);
        }
    }

    /** Unpacks the library for this computer out of the jar. */
    public static Path unpack(Path folder) throws IOException {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
        boolean arm = arch.contains("aarch64") || arch.contains("arm");

        String platform = os.contains("mac") ? "macos" : (os.contains("win") ? "windows-" : "linux-") + (arm ? "arm64" : "x64");
        String file = os.contains("mac") ? "libbrokken_core.dylib" : os.contains("win") ? "brokken_core.dll" : "libbrokken_core.so";

        // "local" is what a build on your own computer puts in the jar
        for (String place : List.of(platform, "local")) {
            try (InputStream in = RustCore.class.getResourceAsStream("/natives/" + place + "/" + file)) {
                if (in == null) continue;
                byte[] bytes = in.readAllBytes();

                // One folder per build, because Windows locks a library while a game uses it
                Path target = folder.resolve(hash(bytes)).resolve(file);
                if (Files.notExists(target) || Files.size(target) != bytes.length) {
                    Files.createDirectories(target.getParent());
                    Files.write(target, bytes);
                }
                return target;
            }
        }
        throw new IOException("This jar has no Rust library for " + platform);
    }

    private static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes), 0, 8);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The module list, as Rust describes it. */
    public JsonArray modules() {
        return JsonParser.parseString(modules).getAsJsonArray();
    }

    // Filling in the state

    public void flags(int field, long flags) {
        state.setAtIndex(JAVA_LONG, field, flags);
    }

    public void number(int field, double value) {
        state.setAtIndex(JAVA_DOUBLE, field, value);
    }

    public void clear() {
        state.fill((byte) 0);
    }

    /** Runs one moment of a module. False means it panicked, and {@link Host#say} has already been told why. */
    public boolean run(int module, int moment, double[] settings) {
        MemorySegment.copy(settings, 0, values, JAVA_DOUBLE, 0, settings.length);
        changes.fill((byte) 0);
        try {
            return (int) run.invokeExact(module, moment, state, values, (long) settings.length, host, changes) == 0;
        } catch (Throwable e) {
            throw new IllegalStateException("Calling Rust failed", e);
        }
    }

    // Reading the answer

    public boolean changed(int bit) {
        return (changes.getAtIndex(JAVA_LONG, 0) >> bit & 1) != 0;
    }

    public double change(int field) {
        return changes.getAtIndex(JAVA_DOUBLE, field);
    }

    private static String text(MemorySegment start, long length) {
        return new String(start.reinterpret(length).toArray(JAVA_BYTE), StandardCharsets.UTF_8);
    }

    /** An exception that reaches Rust would close the game, so none may leave these. */
    private record Calls(Host host) {
        int collides(int who, double x, double y, double z, double grow) {
            try {
                return host.collides(who != 0, x, y, z, grow) ? 1 : 0;
            } catch (Throwable e) {
                return report(e);
            }
        }

        int isBed(int x, int y, int z) {
            try {
                return host.isBed(x, y, z) ? 1 : 0;
            } catch (Throwable e) {
                return report(e);
            }
        }

        int module(MemorySegment name, long length, int action) {
            try {
                return host.module(text(name, length), action) ? 1 : 0;
            } catch (Throwable e) {
                return report(e);
            }
        }

        void say(MemorySegment text, long length) {
            try {
                host.say(text(text, length));
            } catch (Throwable e) {
                report(e);
            }
        }

        private static int report(Throwable e) {
            e.printStackTrace();
            return 0;
        }
    }
}
