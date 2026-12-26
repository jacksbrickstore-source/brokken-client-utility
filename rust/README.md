# The Rust modules

What each module does is written here. Java shows the menu, hooks into Minecraft and calls this library 20 times a second.

## Try your changes

- `cargo test` checks every module in a second or two, without opening Minecraft.
- `./gradlew build`, from the folder above, builds the library and packs it into the jar for your computer. You need Rust and Java 25.
- Pushing to GitHub builds it for Mac, Windows and Linux and tries every module in the real game.

## Add a module

1. Make `src/modules/bunny_hop.rs`:

   ```rust
   use crate::api::*;

   pub struct BunnyHop;

   impl Module for BunnyHop {
       fn about(&self) -> About {
           About { name: "bunny-hop", description: "Jumps while you run.", category: Category::Movement }
       }

       fn settings(&self) -> Vec<Setting> {
           vec![Setting::switch("only-sprinting", "Wait until you sprint.", true)]
       }

       fn before_tick(&mut self, game: &mut Game, config: &Config) {
           let fast_enough = game.sprinting || !config.on("only-sprinting");
           if game.player.on_ground && game.walking() && fast_enough {
               game.jump();
           }
       }
   }
   ```

2. In `src/modules/mod.rs`, add `mod bunny_hop;` and `Box::new(bunny_hop::BunnyHop),`.
3. Run `cargo test`. It appears in the menu on the next build.

`spider.rs` is the shortest real module. `air_jump.rs` shows one that remembers things between ticks.

## What a module can use

- **Read:** everything in `State` in `src/api.rs`, such as `game.player.position`, `game.touching_wall` or `game.jump_key`.
- **Ask:** `game.world.collides(..)`, `is_bed(..)` and `module_active(..)`.
- **Do:** `game.jump()`, `set_velocity(..)`, `set_timer(..)`, `turn_off()` and `game.world.say(..)`.

If you need something that is not there yet, it takes one line in `api.rs`, one in `ffi.rs` and one in `RustModules.java`.

If your code panics, that module turns off and the message shows in chat. The game keeps running.
