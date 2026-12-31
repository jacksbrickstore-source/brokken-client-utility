//! Everything the installer does to the computer. No window code in here.

use serde_json::{json, Value};
use sha2::{Digest, Sha512};
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::time::Duration;

pub const GAME: &str = "26.4.1";
/// The oldest Fabric Loader the mod works with.
const LOADER_MIN: [u32; 3] = [0, 20, 1];
const MOD_ID: &str = "brokken-utility";
const MOD_FILE: &str = "Brokken Client.jar";
const PROFILE: &str = "brokken-client";
/// Marks the end of an installer that has the mod attached to it.
const MARK: &[u8; 16] = b"BROKKEN-PAYLOAD1";

pub type Result<T> = std::result::Result<T, String>;

/// The mod. On a Mac it sits in the app's Resources folder, elsewhere it is attached to the end of the program.
pub fn payload() -> Result<Vec<u8>> {
    let missing = "This installer is damaged. Download it again.";
    let exe = std::env::current_exe().map_err(|_| missing)?;
    if let Some(dir) = exe.parent() {
        if let Ok(data) = fs::read(dir.join("../Resources/brokken.dat")) {
            return Ok(data);
        }
    }
    let all = fs::read(&exe).map_err(|_| missing)?;
    unpack(&all).map(<[u8]>::to_vec).ok_or_else(|| missing.to_string())
}

/// The layout is: program, mod, length of the mod (8 bytes), MARK.
fn unpack(all: &[u8]) -> Option<&[u8]> {
    let rest = all.strip_suffix(MARK)?;
    let (rest, len) = rest.split_at(rest.len().checked_sub(8)?);
    let len = u64::from_le_bytes(len.try_into().ok()?) as usize;
    Some(&rest[rest.len().checked_sub(len)?..])
}

/// Where Minecraft normally keeps its files.
pub fn default_folder() -> Option<PathBuf> {
    #[cfg(windows)]
    return std::env::var_os("APPDATA").map(|p| PathBuf::from(p).join(".minecraft"));
    #[cfg(target_os = "macos")]
    return std::env::var_os("HOME").map(|p| PathBuf::from(p).join("Library/Application Support/minecraft"));
    #[cfg(not(any(windows, target_os = "macos")))]
    return std::env::var_os("HOME").map(|p| PathBuf::from(p).join(".minecraft"));
}

fn profile_files(folder: &Path) -> Vec<PathBuf> {
    ["launcher_profiles.json", "launcher_profiles_microsoft_store.json"].iter().map(|n| folder.join(n)).filter(|p| p.is_file()).collect()
}

/// True for the official launcher's folder. Other launchers set up Fabric themselves.
pub fn is_official(folder: &Path) -> bool {
    !profile_files(folder).is_empty()
}

fn mods_folder(folder: &Path) -> PathBuf {
    if folder.file_name().is_some_and(|n| n.eq_ignore_ascii_case("mods")) { folder.to_path_buf() } else { folder.join("mods") }
}

/// Writes next to the target first, so a crash or full disk never leaves half a file behind.
fn save(path: &Path, data: &[u8]) -> Result<()> {
    let why = |e: std::io::Error| match e.kind() {
        std::io::ErrorKind::PermissionDenied => "Couldn't write to the Minecraft folder. Close Minecraft and try again.".to_string(),
        _ => format!("Couldn't save {}: {e}", path.file_name().unwrap_or_default().to_string_lossy()),
    };
    if let Some(dir) = path.parent() {
        fs::create_dir_all(dir).map_err(why)?;
    }
    let mut temp = path.as_os_str().to_owned();
    temp.push(".part");
    fs::write(&temp, data).map_err(why)?;
    fs::rename(&temp, path).map_err(|e| {
        let _ = fs::remove_file(&temp);
        why(e)
    })
}

fn get(url: &str) -> Result<Vec<u8>> {
    let site = url.split('/').nth(2).unwrap_or(url);
    let agent = ureq::AgentBuilder::new().timeout_connect(Duration::from_secs(15)).timeout(Duration::from_secs(120)).user_agent("brokken-client-installer/1.3.1").build();
    let mut last = String::new();
    for _ in 0..3 {
        match agent.get(url).call() {
            Ok(answer) => {
                let mut data = Vec::new();
                match answer.into_reader().take(64 << 20).read_to_end(&mut data) {
                    Ok(_) => return Ok(data),
                    Err(e) => last = e.to_string(),
                }
            }
            Err(ureq::Error::Status(code, _)) => last = format!("error {code}"),
            Err(e) => last = e.to_string(),
        }
        std::thread::sleep(Duration::from_millis(800));
    }
    eprintln!("{url}: {last}");
    Err(format!("Couldn't reach {site}. Check your internet and try again."))
}

fn get_json(url: &str) -> Result<Value> {
    serde_json::from_slice(&get(url)?).map_err(|_| "Got an answer that makes no sense. Try again in a minute.".to_string())
}

fn numbers(version: &str) -> [u32; 3] {
    let mut parts = version.split(['.', '+', '-']).map(|p| p.parse().unwrap_or(0));
    [parts.next().unwrap_or(0), parts.next().unwrap_or(0), parts.next().unwrap_or(0)]
}

/// Installs Fabric Loader the way Fabric's own installer does, and returns the version's name in the launcher.
fn fabric_loader(folder: &Path) -> Result<String> {
    let versions = folder.join("versions");
    let ours = format!("-{GAME}");
    let mut have: Vec<([u32; 3], String)> = fs::read_dir(&versions).into_iter().flatten().flatten().filter_map(|e| {
        let name = e.file_name().into_string().ok()?;
        let loader = name.strip_prefix("fabric-loader-")?.strip_suffix(&ours)?;
        let v = numbers(loader);
        (v >= LOADER_MIN && e.path().join(format!("{name}.json")).is_file()).then_some((v, name))
    }).collect();
    have.sort();
    if let Some((_, name)) = have.pop() {
        return Ok(name);
    }
    let list = get_json(&format!("https://meta.fabricmc.net/v2/versions/loader/{GAME}"))?;
    let loader = list.as_array().into_iter().flatten()
        .filter(|v| v["loader"]["stable"] == true)
        .filter_map(|v| v["loader"]["version"].as_str())
        .find(|v| numbers(v) >= LOADER_MIN)
        .ok_or("Fabric has no loader for this Minecraft version right now. Try again later.")?;
    let profile = get(&format!("https://meta.fabricmc.net/v2/versions/loader/{GAME}/{loader}/profile/json"))?;
    let id = serde_json::from_slice::<Value>(&profile).ok().and_then(|p| p["id"].as_str().map(String::from))
        .filter(|id| !id.contains(['/', '\\']) && !id.contains(".."))
        .ok_or("Fabric sent an answer that makes no sense. Try again in a minute.")?;
    save(&versions.join(&id).join(format!("{id}.json")), &profile)?;
    Ok(id)
}

/// Reads the id and version out of a mod.
fn describe(path: &Path) -> Option<(String, String)> {
    let mut zip = zip::ZipArchive::new(fs::File::open(path).ok()?).ok()?;
    let mut text = String::new();
    zip.by_name("fabric.mod.json").ok()?.take(1 << 20).read_to_string(&mut text).ok()?;
    let info: Value = serde_json::from_str(&text).ok()?;
    Some((info["id"].as_str()?.to_string(), info["version"].as_str()?.to_string()))
}

fn installed(mods: &Path) -> Vec<(PathBuf, String, String)> {
    fs::read_dir(mods).into_iter().flatten().flatten().map(|e| e.path())
        .filter(|p| p.extension().is_some_and(|x| x.eq_ignore_ascii_case("jar")))
        .filter_map(|p| describe(&p).map(|(id, v)| (p, id, v))).collect()
}

fn fabric_api(mods: &Path) -> Result<()> {
    if installed(mods).iter().any(|(_, id, v)| id == "fabric-api" && v.ends_with(&format!("+{GAME}"))) {
        return Ok(());
    }
    let list = get_json(&format!("https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%22{GAME}%22%5D&loaders=%5B%22fabric%22%5D&include_changelog=false"))?;
    let all = list.as_array().cloned().unwrap_or_default();
    let pick = all.iter().find(|v| v["version_type"] == "release").or(all.first()).ok_or("Fabric API isn't available right now. Try again later.")?;
    let files = pick["files"].as_array().cloned().unwrap_or_default();
    let file = files.iter().find(|f| f["primary"] == true).or(files.first()).ok_or("Fabric API isn't available right now. Try again later.")?;
    let (url, name, hash) = (file["url"].as_str().unwrap_or(""), file["filename"].as_str().unwrap_or(""), file["hashes"]["sha512"].as_str().unwrap_or(""));
    if !url.starts_with("https://cdn.modrinth.com/") || name.contains(['/', '\\']) || !name.ends_with(".jar") {
        return Err("Fabric API isn't available right now. Try again later.".into());
    }
    let data = get(url)?;
    let sum: String = Sha512::digest(&data).iter().map(|b| format!("{b:02x}")).collect();
    if sum != hash {
        return Err("The Fabric API download was damaged. Try again.".into());
    }
    save(&mods.join(name), &data)
}

fn base64(data: &[u8]) -> String {
    const ABC: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    data.chunks(3).flat_map(|c| {
        let n = (c[0] as u32) << 16 | (*c.get(1).unwrap_or(&0) as u32) << 8 | *c.get(2).unwrap_or(&0) as u32;
        (0..4).map(move |i| if i > c.len() { '=' } else { ABC[(n >> (18 - 6 * i) & 63) as usize] as char })
    }).collect()
}

/// The time in the form the launcher uses, without a date library.
fn now() -> String {
    let secs = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0) as i64;
    let (days, s) = (secs / 86400, secs % 86400);
    let z = days + 719468;
    let (era, doe) = (z / 146097, z % 146097);
    let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let (d, m) = (doy - (153 * mp + 2) / 5 + 1, if mp < 10 { mp + 3 } else { mp - 9 });
    let y = yoe + era * 400 + (m <= 2) as i64;
    format!("{y:04}-{m:02}-{d:02}T{:02}:{:02}:{:02}.000Z", s / 3600, s / 60 % 60, s % 60)
}

fn edit_profiles(folder: &Path, change: impl Fn(&mut serde_json::Map<String, Value>)) -> Result<()> {
    for file in profile_files(folder) {
        let old = fs::read(&file).map_err(|_| "Couldn't read the launcher's profiles. Close the launcher and try again.")?;
        let mut all: Value = serde_json::from_slice(&old).map_err(|_| "The launcher's profile list is damaged. Open the Minecraft Launcher once, close it and try again.")?;
        if !all["profiles"].is_object() {
            all["profiles"] = json!({});
        }
        change(all["profiles"].as_object_mut().unwrap());
        save(&file.with_extension("json.brokken-backup"), &old)?;
        save(&file, &serde_json::to_vec_pretty(&all).unwrap())?;
    }
    Ok(())
}

/// Puts the mod and what it needs into the folder. `say` gets a line of text and how far along it is, 0 to 1.
pub fn install(folder: &Path, payload: &[u8], say: &dyn Fn(&str, f32)) -> Result<()> {
    if !folder.is_dir() {
        return Err("Minecraft isn't set up here yet. Open the Minecraft Launcher once, then try again.".into());
    }
    let mods = mods_folder(folder);
    let official = is_official(folder);
    let mut version = None;
    if official {
        say("Installing Fabric", 0.1);
        version = Some(fabric_loader(folder)?);
    }
    say("Getting Fabric API", 0.35);
    fabric_api(&mods)?;
    say("Installing Brokken Client", 0.75);
    let target = mods.join(MOD_FILE);
    for (path, id, _) in installed(&mods) {
        if id == MOD_ID && path != target {
            // An older copy would be loaded instead of the new one
            fs::remove_file(&path).map_err(|_| "Couldn't replace the old version. Close Minecraft and try again.")?;
        }
    }
    save(&target, payload)?;
    if let Some(version) = version {
        say("Adding it to your launcher", 0.92);
        let icon = format!("data:image/png;base64,{}", base64(include_bytes!("../assets/profile.png")));
        edit_profiles(folder, |profiles| {
            let created = profiles.get(PROFILE).and_then(|p| p["created"].as_str()).map(String::from).unwrap_or_else(now);
            let entry = profiles.entry(PROFILE).or_insert_with(|| json!({}));
            if !entry.is_object() {
                *entry = json!({});
            }
            // Keep anything the player set, such as memory
            entry["name"] = json!("Brokken Client");
            entry["type"] = json!("custom");
            entry["icon"] = json!(icon);
            entry["created"] = json!(created);
            entry["lastUsed"] = json!(now());
            entry["lastVersionId"] = json!(version);
        })?;
    }
    say("Done", 1.0);
    Ok(())
}

/// Takes the mod and its launcher profile out again. Fabric, Fabric API, worlds and settings stay.
pub fn remove(folder: &Path) -> Result<bool> {
    let mut found = false;
    for (path, id, _) in installed(&mods_folder(folder)) {
        if id == MOD_ID {
            fs::remove_file(&path).map_err(|_| "Couldn't remove it. Close Minecraft and try again.")?;
            found = true;
        }
    }
    edit_profiles(folder, |profiles| {
        profiles.shift_remove(PROFILE);
    })?;
    Ok(found)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn payload_round_trip() {
        let mut all = b"program".to_vec();
        all.extend(b"the mod");
        all.extend(7u64.to_le_bytes());
        all.extend(MARK);
        assert_eq!(unpack(&all), Some(&b"the mod"[..]));
        assert_eq!(unpack(b"program"), None);
        let mut bad = u64::MAX.to_le_bytes().to_vec();
        bad.extend(MARK);
        assert_eq!(unpack(&bad), None);
    }

    #[test]
    fn small_helpers() {
        assert_eq!(base64(b"Man"), "TWFu");
        assert_eq!(base64(b"Ma"), "TWE=");
        assert_eq!(base64(b"M"), "TQ==");
        assert!(numbers("0.20.1") >= LOADER_MIN && numbers("0.19.5") < LOADER_MIN && numbers("1.0.0") > LOADER_MIN);
        assert!(now().starts_with("20") && now().len() == 24);
    }
}
