//! The bridge to `RustCore.java`. Keep the two in step, and raise [`ABI`] when the layout changes.

use crate::api::*;
use crate::modules;
use std::ffi::c_int;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::{Mutex, OnceLock};

/// Java refuses to run a library with another number.
pub const ABI: c_int = 1;

struct Slot {
    module: Box<dyn Module>,
    settings: Vec<Setting>,
}

fn slots() -> &'static Mutex<Vec<Slot>> {
    static SLOTS: OnceLock<Mutex<Vec<Slot>>> = OnceLock::new();
    SLOTS.get_or_init(|| Mutex::new(modules::all().into_iter().map(|module| Slot { settings: module.settings(), module }).collect()))
}

// ---- layout: every field is 8 bytes ----

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct RawBody {
    pub flags: u64,
    pub position: [f64; 3],
    pub velocity: [f64; 3],
}

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct RawState {
    pub flags: u64,
    pub yaw: f64,
    pub pitch: f64,
    pub forward: f64,
    pub strafe: f64,
    pub bottom: f64,
    pub player: RawBody,
    pub vehicle: RawBody,
}

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct RawChanges {
    pub flags: u64,
    pub velocity: [f64; 3],
    pub vehicle_velocity: [f64; 3],
    pub timer: f64,
}

/// Functions in Java that Rust may call while a module runs.
#[repr(C)]
#[derive(Clone, Copy)]
pub struct Host {
    /// who (0 player, 1 vehicle), x, y, z, grow
    pub collides: extern "C" fn(c_int, f64, f64, f64, f64) -> c_int,
    pub is_bed: extern "C" fn(c_int, c_int, c_int) -> c_int,
    /// name, length, what to do (0 ask, 1 turn on, 2 turn off)
    pub module: extern "C" fn(*const u8, usize, c_int) -> c_int,
    pub say: extern "C" fn(*const u8, usize),
}

impl World for Host {
    fn collides(&self, who: Who, by: Vec3, grow: f64) -> bool {
        (self.collides)((who == Who::Vehicle) as c_int, by.x, by.y, by.z, grow) != 0
    }

    fn is_bed(&self, x: i32, y: i32, z: i32) -> bool {
        (self.is_bed)(x, y, z) != 0
    }

    fn module_active(&self, name: &str) -> bool {
        (self.module)(name.as_ptr(), name.len(), 0) != 0
    }

    fn set_module(&self, name: &str, on: bool) {
        (self.module)(name.as_ptr(), name.len(), if on { 1 } else { 2 });
    }

    fn say(&self, text: &str) {
        (self.say)(text.as_ptr(), text.len());
    }
}

fn body(raw: &RawBody) -> Body {
    let flag = |bit: u32| raw.flags >> bit & 1 != 0;
    let [x, y, z] = raw.position;
    Body { position: Vec3 { x, y, z }, on_ground: flag(1), under_water: flag(2), in_lava: flag(3), no_physics: flag(4) }
}

fn state(raw: &RawState) -> State {
    let flag = |bit: u32| raw.flags >> bit & 1 != 0;
    State {
        player: body(&raw.player),
        vehicle: (raw.vehicle.flags & 1 != 0).then(|| body(&raw.vehicle)),
        yaw: raw.yaw,
        pitch: raw.pitch,
        forward: raw.forward,
        strafe: raw.strafe,
        sneaking: flag(0),
        sprinting: flag(1),
        jumping: flag(2),
        touching_wall: flag(3),
        on_ladder: flag(4),
        holding_ladder: flag(5),
        in_climbable_snow: flag(6),
        jump_key: flag(7),
        sneak_key: flag(8),
        in_menu: flag(9),
        freecam: flag(10),
        bottom: raw.bottom,
    }
}

fn vec3([x, y, z]: [f64; 3]) -> Vec3 {
    Vec3 { x, y, z }
}

impl From<Changes> for RawChanges {
    fn from(changes: Changes) -> Self {
        let flags = changes.velocity.is_some() as u64
            | (changes.vehicle_velocity.is_some() as u64) << 1
            | (changes.timer.is_some() as u64) << 2
            | (changes.jump as u64) << 3
            | (changes.turn_off as u64) << 4;
        let array = |v: Option<Vec3>| v.map_or([0.0; 3], |v| [v.x, v.y, v.z]);
        Self { flags, velocity: array(changes.velocity), vehicle_velocity: array(changes.vehicle_velocity), timer: changes.timer.unwrap_or(1.0) }
    }
}

// ---- functions Java calls ----

#[unsafe(no_mangle)]
pub extern "C" fn brokken_abi() -> c_int {
    ABI
}

/// The module list as JSON. The text lives as long as the game does. Writes its length to `length`.
///
/// # Safety
/// `length` must point to 8 writable bytes.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn brokken_describe(length: *mut u64) -> *const u8 {
    static TEXT: OnceLock<String> = OnceLock::new();
    let text = catch_unwind(|| TEXT.get_or_init(describe).as_str()).unwrap_or("[]");
    unsafe { *length = text.len() as u64 };
    text.as_ptr()
}

/// Runs one moment of one module. Returns 0 when it went well and 1 when the module panicked.
///
/// # Safety
/// The pointers must be valid, and `values` must hold `count` numbers.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn brokken_run(
    index: c_int,
    moment: c_int,
    raw: *const RawState,
    values: *const f64,
    count: usize,
    host: *const Host,
    out: *mut RawChanges,
) -> c_int {
    let (raw, host) = unsafe { (*raw, *host) };
    let values = if count == 0 { &[] } else { unsafe { std::slice::from_raw_parts(values, count) } };

    // Taken out of the list while it runs, so a module that switches another one on cannot get stuck
    let Some(mut slot) = take(index) else { return 1 };
    let result = catch_unwind(AssertUnwindSafe(|| {
        let mut game = Game::new(state(&raw), vec3(raw.player.velocity), vec3(raw.vehicle.velocity), &host);
        let moment = match moment {
            0 => Moment::Enable,
            1 => Moment::Disable,
            2 => Moment::BeforeTick,
            _ => Moment::AfterTick,
        };
        run(slot.module.as_mut(), moment, &mut game, &Config::new(&slot.settings, values));
        RawChanges::from(game.changes())
    }));
    put_back(index, slot);

    match result {
        Ok(changes) => {
            unsafe { *out = changes };
            0
        }
        Err(problem) => {
            let text = problem.downcast_ref::<String>().map(String::as_str).or(problem.downcast_ref::<&str>().copied()).unwrap_or("unknown problem");
            host.say(text);
            1
        }
    }
}

/// Stands in for a module while it runs.
struct Busy;

impl Module for Busy {
    fn about(&self) -> About {
        About { name: "busy", description: "", category: Category::Misc }
    }
}

fn take(index: c_int) -> Option<Slot> {
    let mut slots = slots().lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let slot = slots.get_mut(usize::try_from(index).ok()?)?;
    Some(std::mem::replace(slot, Slot { module: Box::new(Busy), settings: Vec::new() }))
}

fn put_back(index: c_int, slot: Slot) {
    slots().lock().unwrap_or_else(|poisoned| poisoned.into_inner())[index as usize] = slot;
}

// ---- JSON ----

fn quote(text: &str) -> String {
    let mut out = String::from("\"");
    for c in text.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            c if (c as u32) < 0x20 => out.push_str(&format!("\\u{:04x}", c as u32)),
            c => out.push(c),
        }
    }
    out.push('"');
    out
}

fn describe() -> String {
    let number = |value: Option<f64>| value.map_or("null".to_string(), |value| format!("{value:?}"));
    let mut modules = Vec::new();
    for slot in slots().lock().unwrap_or_else(|poisoned| poisoned.into_inner()).iter() {
        let about = slot.module.about();
        let settings: Vec<String> = slot
            .settings
            .iter()
            .map(|setting| {
                let kind = match &setting.kind {
                    Kind::Switch => "\"kind\":\"switch\"".to_string(),
                    Kind::Number { min, max, slider_max } => {
                        format!("\"kind\":\"number\",\"min\":{},\"max\":{},\"sliderMax\":{}", number(*min), number(*max), number(*slider_max))
                    }
                    Kind::Choice(choices) => {
                        format!("\"kind\":\"choice\",\"choices\":[{}]", choices.iter().map(|choice| quote(choice)).collect::<Vec<_>>().join(","))
                    }
                };
                let when = setting.shown_when.map_or(String::new(), |(name, on)| format!(",\"when\":{},\"whenOn\":{on}", quote(name)));
                format!("{{\"name\":{},\"description\":{},\"default\":{:?},{kind}{when}}}", quote(setting.name), quote(setting.description), setting.default)
            })
            .collect();
        modules.push(format!(
            "{{\"name\":{},\"description\":{},\"category\":\"{:?}\",\"settings\":[{}]}}",
            quote(about.name),
            quote(about.description),
            about.category,
            settings.join(",")
        ));
    }
    format!("[{}]", modules.join(","))
}
