use crate::api::*;

#[derive(Default)]
pub struct AntiVoid {
    /// We turned Flight on, so we turn it off again.
    started_flight: bool,
}

impl AntiVoid {
    fn stop_flight(&mut self, game: &Game) {
        if self.started_flight {
            game.world.set_module("flight", false);
            self.started_flight = false;
        }
    }
}

impl Module for AntiVoid {
    fn about(&self) -> About {
        About { name: "anti-void", description: "Tries to stop you from falling into the void.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![Setting::choice("mode", "Jump back up, or turn on Flight.", &["Jump", "Flight"])]
    }

    fn on_disable(&mut self, game: &mut Game, _config: &Config) {
        self.stop_flight(game);
    }

    fn before_tick(&mut self, game: &mut Game, config: &Config) {
        let y = game.player.position.y;
        let in_void = y <= game.bottom && y >= game.bottom - 15.0;

        if in_void && config.choice("mode") == "Jump" {
            game.jump();
        } else if in_void {
            if !game.world.module_active("flight") {
                game.world.set_module("flight", true);
                self.started_flight = true;
            }
        } else {
            self.stop_flight(game);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn at(y: f64) -> State {
        State { player: Body { position: Vec3::new(0.0, y, 0.0), ..Body::default() }, bottom: -64.0, ..State::default() }
    }

    #[test]
    fn jumps_in_the_void() {
        let tick = |y| try_module(&mut AntiVoid::default(), Moment::BeforeTick, at(y), Vec3::default(), &TestWorld::default(), &[]).jump;
        assert!(tick(-65.0));
        assert!(!tick(-60.0));
        assert!(!tick(-90.0), "too deep to save");
    }

    #[test]
    fn flight_goes_off_again_unless_you_had_it_on() {
        let world = TestWorld::default();
        let mut module = AntiVoid::default();
        let mut tick = |y| try_module(&mut module, Moment::BeforeTick, at(y), Vec3::default(), &world, &[("mode", 1.0)]);
        tick(-65.0);
        assert!(world.module_active("flight"));
        tick(-60.0);
        assert!(!world.module_active("flight"));

        world.set_module("flight", true);
        tick(-65.0);
        tick(-60.0);
        assert!(world.module_active("flight"));
    }
}
