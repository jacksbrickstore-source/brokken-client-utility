use crate::api::*;

pub struct AutoJump;

impl Module for AutoJump {
    fn about(&self) -> About {
        About { name: "auto-jump", description: "Jumps for you.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![
            Setting::choice("mode", "A normal jump, or a small hop.", &["Jump", "LowHop"]),
            Setting::choice("jump-if", "When to jump.", &["Always", "Walking", "Sprinting"]),
            Setting::number("velocity-height", "How high a low hop goes.", 0.25).min(0.0).slider_max(2.0),
        ]
    }

    fn before_tick(&mut self, game: &mut Game, config: &Config) {
        let wanted = match config.choice("jump-if") {
            "Sprinting" => game.sprinting && game.walking(),
            "Walking" => game.walking(),
            _ => true,
        };
        if !wanted || !game.player.on_ground || game.sneaking {
            return;
        }

        if config.choice("mode") == "Jump" {
            game.jump();
        } else {
            game.set_velocity_y(config.number("velocity-height"));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn on_ground(state: State) -> State {
        State { player: Body { on_ground: true, ..state.player }, ..state }
    }

    fn tick(state: State, set: &[(&str, f64)]) -> Changes {
        try_module(&mut AutoJump, Moment::BeforeTick, state, Vec3::default(), &TestWorld::default(), set)
    }

    #[test]
    fn jumps_from_the_ground() {
        assert!(tick(on_ground(State::default()), &[]).jump);
        assert!(!tick(State::default(), &[]).jump);
        assert!(!tick(on_ground(State { sneaking: true, ..State::default() }), &[]).jump);
    }

    #[test]
    fn waits_until_walking() {
        assert!(!tick(on_ground(State::default()), &[("jump-if", 1.0)]).jump);
        assert!(tick(on_ground(State { strafe: 1.0, ..State::default() }), &[("jump-if", 1.0)]).jump);
        assert!(!tick(on_ground(State { strafe: 1.0, ..State::default() }), &[("jump-if", 2.0)]).jump);
    }

    #[test]
    fn low_hop_is_a_push() {
        let changes = tick(on_ground(State::default()), &[("mode", 1.0)]);
        assert!(!changes.jump);
        assert_eq!(changes.velocity, Some(Vec3::new(0.0, 0.25, 0.0)));
    }
}
