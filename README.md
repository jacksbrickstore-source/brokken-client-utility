# Brokken Client Utility

The Brokken menu with the modules from Meteor Client and Wurst Client, for Minecraft 26.4 and 26.4.1 on Fabric.

Built on [Meteor Client](https://github.com/MeteorDevelopment/meteor-client) and [Wurst Client](https://github.com/Wurst-Imperium/Wurst7). See `NOTICE.md` for credits. Licensed under the GPL v3.

## Install

1. Put the jar and [Fabric API](https://modrinth.com/mod/fabric-api) in your mods folder.
2. Take out Meteor Client and Wurst Client if you have them. They are already inside this mod.
3. Press **Right Shift** in game.

Meteor commands start with `.` and Wurst commands start with `,`.

**Many servers ban clients like this one.** Check a server's rules first.

## Build it

You need Java 25. Run `./gradlew build` on Mac or Linux, or `gradlew.bat build` on Windows. The jar appears in `build/libs`.

On GitHub, every push builds the jar for you: open **Actions**, pick the newest run and download **brokken-client-utility**.

The jar also holds a full copy of this source in `META-INF/source`.
