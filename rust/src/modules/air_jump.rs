use crate::api::*;

#[derive(Default)]
pub struct AirJump {
    level: i64,
    jump_was_down: bool,
    sneak_was_down: bool,
}

fn block_height(game: &Game) -> i64 {
    game.player.position.y.floor() as i64
}

impl Module for AirJump {
    fn about(&self) -> About {
        About { name: "air-jump", description: "Lets you jump in the air.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![Setting::switch("maintain-level", "Stay at the same height while you hold jump.", false)]
    }

    fn on_enable(&mut self, game: &mut Game, _config: &Config) {
        self.level = block_height(game);
        self.jump_was_down = game.jump_key;
        self.sneak_was_down = game.sneak_key;
    }

    fn before_tick(&mut self, game: &mut Game, config: &Config) {
        let jump_pressed = game.jump_key && !self.jump_was_down;
        let sneak_pressed = game.sneak_key && !self.sneak_was_down;
        self.jump_was_down = game.jump_key;
        self.sneak_was_down = game.sneak_key;

        if game.freecam || game.in_menu || game.player.on_ground {
            return;
        }

        if jump_pressed {
            self.level = block_height(game);
            game.jump();
        } else if sneak_pressed {
            self.level -= 1;
        }

        if config.on("maintain-level") && game.jump_key && block_height(game) == self.level {
            game.jump();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn air(y: f64, jump_key: bool) -> State {
        State { player: Body { position: Vec3::new(0.0, y, 0.0), ..Body::default() }, jump_key, ..State::default() }
    }

    fn tick(module: &mut AirJump, state: State, level: f64) -> bool {
        try_module(module, Moment::BeforeTick, state, Vec3::default(), &TestWorld::default(), &[("maintain-level", level)]).jump
    }

    #[test]
    fn one_jump_per_press() {
        let mut module = AirJump::default();
        assert!(tick(&mut module, air(80.5, true), 0.0));
        assert!(!tick(&mut module, air(80.9, true), 0.0), "holding the key is not a new press");
        assert!(!tick(&mut module, air(80.7, false), 0.0));
        assert!(tick(&mut module, air(80.2, true), 0.0));
    }

    #[test]
    fn keeps_its_level() {
        let mut module = AirJump::default();
        assert!(tick(&mut module, air(80.5, true), 1.0));
        assert!(!tick(&mut module, air(81.6, true), 1.0), "still above it");
        assert!(tick(&mut module, air(80.9, true), 1.0), "back at the level");
    }

    #[test]
    fn the_ground_does_not_count() {
        let mut state = air(64.0, true);
        state.player.on_ground = true;
        assert!(!tick(&mut AirJump::default(), state, 0.0));
    }
}
