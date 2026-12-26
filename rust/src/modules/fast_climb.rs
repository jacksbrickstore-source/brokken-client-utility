use crate::api::*;

#[derive(Default)]
pub struct FastClimb {
    timer_changed: bool,
}

fn climbing(game: &Game) -> bool {
    (game.touching_wall || game.jumping) && (game.on_ladder || game.in_climbable_snow)
}

impl FastClimb {
    fn reset_timer(&mut self, game: &mut Game) {
        if self.timer_changed {
            game.reset_timer();
            self.timer_changed = false;
        }
    }
}

impl Module for FastClimb {
    fn about(&self) -> About {
        About { name: "fast-climb", description: "Climb ladders and vines faster.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![
            Setting::switch("timer-mode", "Speed up the game while climbing instead of pushing you.", false),
            Setting::number("climb-speed", "How fast you climb.", 0.2872).min(0.0).slider_max(1.0).shown_when("timer-mode", false),
            Setting::number("timer", "How much faster the game runs while climbing.", 1.436).min(1.0).slider_max(10.0).shown_when("timer-mode", true),
        ]
    }

    fn on_disable(&mut self, game: &mut Game, _config: &Config) {
        self.reset_timer(game);
    }

    fn before_tick(&mut self, game: &mut Game, config: &Config) {
        if config.on("timer-mode") && climbing(game) {
            self.timer_changed = true;
            game.set_timer(config.number("timer"));
        } else {
            self.reset_timer(game);
        }
    }

    fn after_tick(&mut self, game: &mut Game, config: &Config) {
        if !config.on("timer-mode") && climbing(game) {
            game.set_velocity_y(config.number("climb-speed"));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tick(module: &mut FastClimb, moment: Moment, on_ladder: bool, timer: f64) -> Changes {
        let state = State { touching_wall: true, on_ladder, ..State::default() };
        try_module(module, moment, state, Vec3::default(), &TestWorld::default(), &[("timer-mode", timer)])
    }

    #[test]
    fn pushes_you_up_a_ladder() {
        let mut module = FastClimb::default();
        assert_eq!(tick(&mut module, Moment::AfterTick, true, 0.0).velocity, Some(Vec3::new(0.0, 0.2872, 0.0)));
        assert_eq!(tick(&mut module, Moment::AfterTick, false, 0.0).velocity, None);
    }

    #[test]
    fn puts_the_timer_back_once() {
        let mut module = FastClimb::default();
        assert_eq!(tick(&mut module, Moment::BeforeTick, true, 1.0).timer, Some(1.436));
        assert_eq!(tick(&mut module, Moment::BeforeTick, false, 1.0).timer, Some(1.0));
        assert_eq!(tick(&mut module, Moment::BeforeTick, false, 1.0).timer, None);
        tick(&mut module, Moment::BeforeTick, true, 1.0);
        assert_eq!(tick(&mut module, Moment::Disable, true, 1.0).timer, Some(1.0));
    }
}
