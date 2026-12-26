# Credits and license

Brokken Client Utility is free and open source software under the **GNU General Public License, version 3**. The full text is in `LICENSE`.

**This client uses code from these projects:**

| Project | Copyright | Taken from |
|---|---|---|
| [Meteor Client](https://github.com/MeteorDevelopment/meteor-client) | Copyright (c) Meteor Development | commit `d55aa7a`, 25 December 2026 |
| [Wurst Client](https://github.com/Wurst-Imperium/Wurst7) | Copyright (c) 2014-2026 Wurst-Imperium and contributors | commit `3fc9e15`, 16 December 2026 |
| [Inter](https://rsms.me/inter/) font | Copyright (c) The Inter Project Authors | SIL Open Font License 1.1 |

Neither team made or endorses this client. Please don't ask them for help with it.

## What was changed (25 December 2026)

- Both clients were joined into one mod with one mod ID, `brokken-utility`.
- A new menu in the Brokken style replaces both old menus. It is in `src/main/java/brokken`.
- Wurst modules appear in the same list as Meteor modules, with shared keybinds, friends and profiles.
- Turning a module on turns off the other client's version of it.
- Wurst commands start with a comma instead of a dot.
- Removed: usage counting, update checks, online pings, capes, the Wurst alt manager button and Server Finder button.
- Removed: ForceOP, which guesses other players' passwords, and CrashChest, which locks players out of servers.
- Version 1.1.0: names and logos of both projects no longer appear in the client, except on the About page, which credits them.
- Version 1.2.0: Air Jump, Anti Void, Auto Jump, Fast Climb, Parkour, Reverse Step and Spider were rewritten in Rust, in `rust/src/modules`, based on the Meteor Client versions.

Changed files from either project carry a note at the top.
