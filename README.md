# Brokken Client Utility

The Brokken menu with over 300 modules, for Minecraft 26.4 and 26.4.1 on Fabric.

## Install

1. Put the jar and [Fabric API](https://modrinth.com/mod/fabric-api) in your mods folder.
2. Take out other utility clients.
3. Press **Right Shift** in game.

Commands start with `.` or `,`. Type `.commands` or `,help` in chat to list them.

**Many servers ban clients like this one.** Check a server's rules first.

## Build it

You need Java 25 and [Rust](https://rustup.rs). Run `./gradlew build` on Mac or Linux, or `gradlew.bat build` on Windows. The jar appears in `build/libs`. The newest tested jar is also on the [`jar` branch](https://github.com/jacksbrickstore-source/brokken-client-utility/tree/jar).

The modules are moving to Rust, one batch at a time. See [rust\/README.md](rust\/README.md) to work on them.

## License

Free software under the GPL v3, built on other open source projects. See [NOTICE.md](NOTICE.md) for credits and [LICENSE](LICENSE) for the terms. The credits are also on the **About** page in the menu.
