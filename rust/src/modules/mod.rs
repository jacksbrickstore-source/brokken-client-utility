//! One file per module. To add yours: make the file, then add it to both lists below.

use crate::api::Module;

mod air_jump;
mod anti_void;
mod auto_jump;
mod fast_climb;
mod parkour;
mod reverse_step;
mod spider;

/// Every module, in no particular order. The menu sorts them.
pub fn all() -> Vec<Box<dyn Module>> {
    vec![
        Box::new(air_jump::AirJump::default()),
        Box::new(anti_void::AntiVoid::default()),
        Box::new(auto_jump::AutoJump),
        Box::new(fast_climb::FastClimb::default()),
        Box::new(parkour::Parkour),
        Box::new(reverse_step::ReverseStep),
        Box::new(spider::Spider),
    ]
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::api::*;

    #[test]
    fn names_are_unique_and_tidy() {
        let mut names = Vec::new();
        for module in all() {
            let about = module.about();
            assert!(about.name.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '-'), "{}", about.name);
            assert!(!about.description.is_empty(), "{} has no description", about.name);
            assert!(!names.contains(&about.name), "two modules are called {}", about.name);
            names.push(about.name);

            let settings = module.settings();
            for (i, setting) in settings.iter().enumerate() {
                assert!(!settings[..i].iter().any(|other| other.name == setting.name), "{} has {} twice", about.name, setting.name);
                if let Some((other, _)) = setting.shown_when {
                    assert!(settings.iter().any(|setting| setting.name == other && setting.kind == Kind::Switch), "{other} is not a switch");
                }
            }
        }
    }

    /// Runs every module with every on/off and choice setting, which catches misspelled setting names.
    #[test]
    fn nothing_panics() {
        for mut module in all() {
            let settings = module.settings();
            let mut variants: Vec<Vec<(&str, f64)>> = vec![vec![]];
            for setting in &settings {
                let count = match setting.kind {
                    Kind::Switch => 2,
                    Kind::Choice(choices) => choices.len(),
                    Kind::Number { .. } => continue,
                };
                variants = variants.iter().flat_map(|old| (0..count).map(move |value| [old.clone(), vec![(setting.name, value as f64)]].concat())).collect();
            }
            for set in variants {
                for on in [false, true] {
                    let body = Body { on_ground: on, ..Body::default() };
                    let state =
                        State { player: body, vehicle: on.then_some(body), touching_wall: on, on_ladder: on, forward: 1.0, jump_key: !on, ..State::default() };
                    for moment in [Moment::Enable, Moment::BeforeTick, Moment::AfterTick, Moment::Disable] {
                        try_module(module.as_mut(), moment, state, Vec3::default(), &TestWorld::default(), &set);
                    }
                }
            }
        }
    }
}
