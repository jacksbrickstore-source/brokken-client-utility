use crate::api::*;

pub struct ReverseStep;

/// On the ground, with something to land on close below.
fn can_snap(game: &Game, who: Who, body: &Body, distance: f64) -> bool {
    body.on_ground
        && !body.under_water
        && !body.in_lava
        && !body.no_physics
        && !game.jump_key
        && game.world.collides(who, Vec3::new(0.0, -(distance + 0.01), 0.0), 0.0)
}

/// Beds bounce you, so stepping down from one goes wrong. Checks every block the player's feet can touch.
fn on_bed(game: &Game) -> bool {
    let Vec3 { x, y, z } = game.player.position;
    let side = |at: f64| match at - at.floor() {
        part if part <= 0.3 => -1..=0,
        part if part >= 0.7 => 0..=1,
        _ => 0..=0,
    };
    side(x).any(|dx| side(z).any(|dz| game.world.is_bed(x.floor() as i32 + dx, y.floor() as i32, z.floor() as i32 + dz)))
}

impl Module for ReverseStep {
    fn about(&self) -> About {
        About { name: "reverse-step", description: "Drops you down blocks faster.", category: Category::Movement }
    }

    fn settings(&self) -> Vec<Setting> {
        vec![
            Setting::number("fall-speed", "How fast you drop.", 3.0).min(0.0).slider_max(10.0),
            Setting::number("fall-distance", "The longest drop this works for, in blocks.", 3.0).min(0.0).slider_max(10.0),
            Setting::switch("vehicles", "Also works while you ride something.", false),
        ]
    }

    fn after_tick(&mut self, game: &mut Game, config: &Config) {
        let speed = config.number("fall-speed");
        let distance = config.number("fall-distance");

        if let Some(vehicle) = game.vehicle.filter(|_| config.on("vehicles")) {
            if can_snap(game, Who::Vehicle, &vehicle, distance) {
                game.set_vehicle_velocity_y(-speed);
            }
        } else if game.walking() && !game.holding_ladder && !on_bed(game) && can_snap(game, Who::Player, &game.player, distance) {
            game.set_velocity_y(-speed);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tick(x: f64, beds: &[(i32, i32, i32)], ground_at: f64, vehicle: bool, set: &[(&str, f64)]) -> Changes {
        let world = TestWorld { solid: Some(Box::new(move |_, by, _| by.y <= -ground_at)), beds: beds.to_vec(), ..TestWorld::default() };
        let body = Body { position: Vec3::new(x, 64.0, 0.5), on_ground: true, ..Body::default() };
        let state = State { player: body, vehicle: vehicle.then_some(body), forward: 1.0, ..State::default() };
        try_module(&mut ReverseStep, Moment::AfterTick, state, Vec3::default(), &world, set)
    }

    #[test]
    fn drops_only_when_the_ground_is_close() {
        assert_eq!(tick(0.5, &[], 2.0, false, &[]).velocity, Some(Vec3::new(0.0, -3.0, 0.0)));
        assert_eq!(tick(0.5, &[], 5.0, false, &[]).velocity, None);
    }

    #[test]
    fn not_from_a_bed() {
        assert_eq!(tick(0.5, &[(0, 64, 0)], 2.0, false, &[]).velocity, None);
        assert_eq!(tick(0.9, &[(1, 64, 0)], 2.0, false, &[]).velocity, None, "feet over the next block");
        assert!(tick(0.5, &[(1, 64, 0)], 2.0, false, &[]).velocity.is_some(), "a bed beside you is fine");
    }

    #[test]
    fn vehicles_are_opt_in() {
        assert_eq!(tick(0.5, &[], 2.0, true, &[("vehicles", 1.0)]).vehicle_velocity, Some(Vec3::new(0.0, -3.0, 0.0)));
        assert_eq!(tick(0.5, &[], 2.0, true, &[]).vehicle_velocity, None);
    }
}
