use crate::api::*;

pub struct Parkour;

impl Module for Parkour {
    fn about(&self) -> About {
        About { name: "parkour", description: "Jumps for you at the edge of a block.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![Setting::number("edge-distance", "How far from the edge to jump.", 0.001).min(0.001).max(0.1)]
    }

    fn after_tick(&mut self, game: &mut Game, config: &Config) {
        if !game.player.on_ground || game.jump_key || game.sneaking || game.sneak_key {
            return;
        }

        // Nothing half a block below a slightly narrower player means we are at the edge
        let below = Vec3::new(0.0, -0.5, 0.0);
        if !game.world.collides(Who::Player, below, -config.number("edge-distance")) {
            game.jump();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tick(ground_below: bool, sneaking: bool) -> bool {
        let world = TestWorld {
            solid: Some(Box::new(move |who, by, grow| {
                assert_eq!((who, by.y, grow), (Who::Player, -0.5, -0.05));
                ground_below
            })),
            ..TestWorld::default()
        };
        let state = State { player: Body { on_ground: true, ..Body::default() }, sneaking, ..State::default() };
        try_module(&mut Parkour, Moment::AfterTick, state, Vec3::default(), &world, &[("edge-distance", 0.05)]).jump
    }

    #[test]
    fn jumps_only_at_the_edge() {
        assert!(tick(false, false));
        assert!(!tick(true, false));
        assert!(!tick(false, true), "sneaking means you want to stay");
    }
}
