//! Everything a module needs.

/// Which page of the menu a module is on.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Category {
    Combat,
    Player,
    Movement,
    Render,
    World,
    Chat,
    Items,
    Fun,
    Misc,
}

/// How a module shows in the menu. `name` uses dashes: "auto-jump" shows as "Auto Jump".
pub struct About {
    pub name: &'static str,
    pub description: &'static str,
    pub category: Category,
}

/// A module. Only `about` is required. Override the moments you care about.
pub trait Module: Send {
    fn about(&self) -> About;

    /// The options on its settings page.
    fn settings(&self) -> Vec<Setting> {
        Vec::new()
    }

    fn on_enable(&mut self, _game: &mut Game, _config: &Config) {}

    fn on_disable(&mut self, _game: &mut Game, _config: &Config) {}

    /// 20 times a second, before the game moves the player.
    fn before_tick(&mut self, _game: &mut Game, _config: &Config) {}

    /// 20 times a second, after the game moved the player.
    fn after_tick(&mut self, _game: &mut Game, _config: &Config) {}
}

// ---- settings ----

#[derive(Clone, Debug, PartialEq)]
pub enum Kind {
    Switch,
    Number { min: Option<f64>, max: Option<f64>, slider_max: Option<f64> },
    Choice(&'static [&'static str]),
}

/// One option. Its value is always kept as a number: 0 or 1 for a switch, the position in the list for a choice.
#[derive(Clone, Debug, PartialEq)]
pub struct Setting {
    pub name: &'static str,
    pub description: &'static str,
    pub kind: Kind,
    pub default: f64,
    pub shown_when: Option<(&'static str, bool)>,
}

impl Setting {
    pub fn switch(name: &'static str, description: &'static str, default: bool) -> Self {
        Self { name, description, kind: Kind::Switch, default: default as u8 as f64, shown_when: None }
    }

    pub fn number(name: &'static str, description: &'static str, default: f64) -> Self {
        Self { name, description, kind: Kind::Number { min: None, max: None, slider_max: None }, default, shown_when: None }
    }

    /// The first choice is the default.
    pub fn choice(name: &'static str, description: &'static str, choices: &'static [&'static str]) -> Self {
        Self { name, description, kind: Kind::Choice(choices), default: 0.0, shown_when: None }
    }

    pub fn min(mut self, value: f64) -> Self {
        if let Kind::Number { min, .. } = &mut self.kind {
            *min = Some(value);
        }
        self
    }

    pub fn max(mut self, value: f64) -> Self {
        if let Kind::Number { max, .. } = &mut self.kind {
            *max = Some(value);
        }
        self
    }

    /// How far the slider goes. You can still type a bigger number.
    pub fn slider_max(mut self, value: f64) -> Self {
        if let Kind::Number { slider_max, .. } = &mut self.kind {
            *slider_max = Some(value);
        }
        self
    }

    /// Hide this option unless the switch called `name` is on (or off).
    pub fn shown_when(mut self, name: &'static str, on: bool) -> Self {
        self.shown_when = Some((name, on));
        self
    }
}

/// The current values of a module's settings.
pub struct Config<'a> {
    settings: &'a [Setting],
    values: &'a [f64],
}

impl<'a> Config<'a> {
    pub fn new(settings: &'a [Setting], values: &'a [f64]) -> Self {
        assert_eq!(settings.len(), values.len(), "one value per setting");
        Self { settings, values }
    }

    /// A misspelled name panics, so `cargo test` catches it.
    fn find(&self, name: &str) -> (&Setting, f64) {
        match self.settings.iter().position(|setting| setting.name == name) {
            Some(i) => (&self.settings[i], self.values[i]),
            None => panic!("there is no setting called \"{name}\""),
        }
    }

    pub fn number(&self, name: &str) -> f64 {
        self.find(name).1
    }

    pub fn on(&self, name: &str) -> bool {
        self.find(name).1 != 0.0
    }

    pub fn choice(&self, name: &str) -> &'static str {
        let (setting, value) = self.find(name);
        match setting.kind {
            Kind::Choice(choices) => choices[value as usize],
            _ => panic!("\"{name}\" is not a choice"),
        }
    }
}

// ---- the game ----

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Vec3 {
    pub x: f64,
    pub y: f64,
    pub z: f64,
}

impl Vec3 {
    pub const fn new(x: f64, y: f64, z: f64) -> Self {
        Self { x, y, z }
    }
}

/// The player, or whatever the player is riding.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Body {
    pub position: Vec3,
    pub on_ground: bool,
    pub under_water: bool,
    pub in_lava: bool,
    pub no_physics: bool,
}

/// What is going on in the game this tick.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct State {
    pub player: Body,
    pub vehicle: Option<Body>,
    pub yaw: f64,
    pub pitch: f64,
    /// Above zero is forward, below zero is back.
    pub forward: f64,
    /// Above zero is left, below zero is right.
    pub strafe: f64,
    pub sneaking: bool,
    pub sprinting: bool,
    pub jumping: bool,
    /// Pushing against a wall.
    pub touching_wall: bool,
    /// On a ladder, vine or anything else you can climb.
    pub on_ladder: bool,
    /// Holding on to a ladder with sneak.
    pub holding_ladder: bool,
    /// In powder snow while wearing leather boots.
    pub in_climbable_snow: bool,
    pub jump_key: bool,
    pub sneak_key: bool,
    pub in_menu: bool,
    pub freecam: bool,
    /// The lowest block height in this world. Below it is the void.
    pub bottom: f64,
}

impl State {
    pub fn walking(&self) -> bool {
        self.forward != 0.0 || self.strafe != 0.0
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Who {
    Player,
    Vehicle,
}

/// Questions only the game can answer. Tests use a pretend one.
pub trait World {
    /// Would this body touch a block if it moved this far? `grow` widens it sideways, below zero shrinks it.
    fn collides(&self, who: Who, by: Vec3, grow: f64) -> bool;
    fn is_bed(&self, x: i32, y: i32, z: i32) -> bool;
    fn module_active(&self, name: &str) -> bool;
    fn set_module(&self, name: &str, on: bool);
    /// Shows a message in chat that only you can see.
    fn say(&self, text: &str);
}

/// What modules changed this tick. Java carries it out afterwards.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Changes {
    pub velocity: Option<Vec3>,
    pub vehicle_velocity: Option<Vec3>,
    pub timer: Option<f64>,
    pub jump: bool,
    pub turn_off: bool,
}

/// The player and the world, for one tick.
pub struct Game<'a> {
    state: State,
    velocity: Vec3,
    vehicle_velocity: Vec3,
    changes: Changes,
    pub world: &'a dyn World,
}

impl std::ops::Deref for Game<'_> {
    type Target = State;

    fn deref(&self) -> &State {
        &self.state
    }
}

impl<'a> Game<'a> {
    pub fn new(state: State, velocity: Vec3, vehicle_velocity: Vec3, world: &'a dyn World) -> Self {
        Self { state, velocity, vehicle_velocity, changes: Changes::default(), world }
    }

    pub fn changes(&self) -> Changes {
        self.changes
    }

    /// Blocks per tick. 0.1 is 2 blocks per second.
    pub fn velocity(&self) -> Vec3 {
        self.velocity
    }

    pub fn set_velocity(&mut self, velocity: Vec3) {
        self.velocity = velocity;
        self.changes.velocity = Some(velocity);
    }

    /// Changes only how fast the player rises or falls.
    pub fn set_velocity_y(&mut self, y: f64) {
        self.set_velocity(Vec3 { y, ..self.velocity });
    }

    pub fn set_vehicle_velocity_y(&mut self, y: f64) {
        self.vehicle_velocity.y = y;
        self.changes.vehicle_velocity = Some(self.vehicle_velocity);
    }

    /// A normal jump, at full height.
    pub fn jump(&mut self) {
        self.changes.jump = true;
    }

    /// Runs the game faster (above 1) or slower (below 1).
    pub fn set_timer(&mut self, speed: f64) {
        self.changes.timer = Some(speed);
    }

    pub fn reset_timer(&mut self) {
        self.set_timer(1.0);
    }

    /// Turns this module off after the tick.
    pub fn turn_off(&mut self) {
        self.changes.turn_off = true;
    }
}

// ---- testing ----

type Collides = Box<dyn Fn(Who, Vec3, f64) -> bool>;

/// A pretend world, so modules can be tested without the game.
#[derive(Default)]
pub struct TestWorld {
    pub solid: Option<Collides>,
    pub beds: Vec<(i32, i32, i32)>,
    pub active: std::cell::RefCell<Vec<String>>,
    pub said: std::cell::RefCell<Vec<String>>,
}

impl World for TestWorld {
    fn collides(&self, who: Who, by: Vec3, grow: f64) -> bool {
        self.solid.as_ref().is_some_and(|solid| solid(who, by, grow))
    }

    fn is_bed(&self, x: i32, y: i32, z: i32) -> bool {
        self.beds.contains(&(x, y, z))
    }

    fn module_active(&self, name: &str) -> bool {
        self.active.borrow().iter().any(|other| other == name)
    }

    fn set_module(&self, name: &str, on: bool) {
        let mut active = self.active.borrow_mut();
        active.retain(|other| other != name);
        if on {
            active.push(name.to_string());
        }
    }

    fn say(&self, text: &str) {
        self.said.borrow_mut().push(text.to_string());
    }
}

/// When to run a module in a test.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Moment {
    Enable,
    Disable,
    BeforeTick,
    AfterTick,
}

pub fn run(module: &mut dyn Module, moment: Moment, game: &mut Game, config: &Config) {
    match moment {
        Moment::Enable => module.on_enable(game, config),
        Moment::Disable => module.on_disable(game, config),
        Moment::BeforeTick => module.before_tick(game, config),
        Moment::AfterTick => module.after_tick(game, config),
    }
}

/// Runs one moment of a module and gives back what it changed. Settings not listed keep their defaults.
pub fn try_module(module: &mut dyn Module, moment: Moment, state: State, velocity: Vec3, world: &TestWorld, set: &[(&str, f64)]) -> Changes {
    let settings = module.settings();
    let mut values: Vec<f64> = settings.iter().map(|setting| setting.default).collect();
    for (name, value) in set {
        let i = settings.iter().position(|setting| setting.name == *name).expect("a setting with that name");
        values[i] = *value;
    }
    let mut game = Game::new(state, velocity, Vec3::default(), world);
    run(module, moment, &mut game, &Config::new(&settings, &values));
    game.changes()
}
