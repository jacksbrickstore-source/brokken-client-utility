use crate::api::*;

pub struct Spider;

impl Module for Spider {
    fn about(&self) -> About {
        About { name: "spider", description: "Climb walls like a spider.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![Setting::number("climb-speed", "How fast you go up walls.", 0.2).min(0.0).slider_max(1.0)]
    }

    fn after_tick(&mut self, game: &mut Game, config: &Config) {
        if game.touching_wall && game.velocity().y < 0.2 {
            game.set_velocity_y(config.number("climb-speed"));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tick(touching_wall: bool, y: f64) -> Changes {
        let state = State { touching_wall, ..State::default() };
        try_module(&mut Spider, Moment::AfterTick, state, Vec3::new(0.1, y, 0.0), &TestWorld::default(), &[("climb-speed", 0.3)])
    }

    #[test]
    fn climbs_only_at_walls() {
        assert_eq!(tick(true, -0.1).velocity, Some(Vec3::new(0.1, 0.3, 0.0)));
        assert_eq!(tick(false, -0.1).velocity, None);
    }

    #[test]
    fn leaves_a_jump_alone() {
        assert_eq!(tick(true, 0.42).velocity, None);
    }
}
