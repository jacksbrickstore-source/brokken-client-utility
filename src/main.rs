//! The window. What happens when you press Install is in install.rs.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod install;

use eframe::egui::{self, Align2, Color32, CornerRadius, FontFamily, FontId, Rect, RichText, Sense, Stroke, Vec2};
use std::path::PathBuf;
use std::sync::mpsc::{channel, Receiver};

const PURPLE: Color32 = Color32::from_rgb(0x97, 0x70, 0xff);
const LIGHT: Color32 = Color32::from_rgb(0xc4, 0xad, 0xff);
const BACK: Color32 = Color32::from_rgb(0x0a, 0x09, 0x0e);
const PANEL: Color32 = Color32::from_rgb(0x17, 0x15, 0x20);
const SOFT: Color32 = Color32::from_rgb(0xa9, 0xa4, 0xb8);
const RED: Color32 = Color32::from_rgb(0xff, 0x6b, 0x81);

enum Message {
    Step(String, f32),
    End(Result<(), String>),
}

enum Page {
    Start,
    Working(String, f32),
    Done,
    Removed(bool),
}

struct App {
    page: Page,
    folder: Option<PathBuf>,
    error: Option<String>,
    news: Option<Receiver<Message>>,
    icon: egui::TextureHandle,
}

fn bold(size: f32) -> FontId {
    FontId::new(size, FontFamily::Name("bold".into()))
}

impl App {
    fn new(cc: &eframe::CreationContext<'_>) -> Self {
        let mut fonts = egui::FontDefinitions::default();
        for (name, data) in [("text", &include_bytes!("../assets/text.otf")[..]), ("bold", &include_bytes!("../assets/bold.otf")[..])] {
            fonts.font_data.insert(name.into(), egui::FontData::from_static(data).into());
        }
        fonts.families.get_mut(&FontFamily::Proportional).unwrap().insert(0, "text".into());
        fonts.families.insert(FontFamily::Name("bold".into()), vec!["bold".into(), "text".into()]);
        cc.egui_ctx.set_fonts(fonts);
        cc.egui_ctx.set_visuals(egui::Visuals::dark());
        let image = image::load_from_memory(include_bytes!("../assets/profile.png")).unwrap().to_rgba8();
        let size = [image.width() as usize, image.height() as usize];
        let icon = cc.egui_ctx.load_texture("icon", egui::ColorImage::from_rgba_unmultiplied(size, &image), egui::TextureOptions::LINEAR);
        App { page: Page::Start, folder: install::default_folder().filter(|f| f.is_dir()), error: None, news: None, icon }
    }

    fn start(&mut self, ctx: &egui::Context) {
        let Some(folder) = self.folder.clone() else { return };
        let (send, news) = channel();
        let ctx = ctx.clone();
        self.error = None;
        self.news = Some(news);
        self.page = Page::Working("Starting".into(), 0.02);
        std::thread::spawn(move || {
            let say = |text: &str, part: f32| {
                let _ = send.send(Message::Step(text.into(), part));
                ctx.request_repaint();
            };
            let end = install::payload().and_then(|data| install::install(&folder, &data, &say));
            let _ = send.send(Message::End(end));
            ctx.request_repaint();
        });
    }

    fn listen(&mut self) {
        while let Some(message) = self.news.as_ref().and_then(|n| n.try_recv().ok()) {
            match message {
                Message::Step(text, part) => self.page = Page::Working(text, part),
                Message::End(end) => {
                    self.news = None;
                    self.page = if end.is_ok() { Page::Done } else { Page::Start };
                    self.error = end.err();
                }
            }
        }
    }
}

fn button(ui: &mut egui::Ui, text: &str, main: bool, enabled: bool) -> bool {
    let (rect, answer) = ui.allocate_exact_size(Vec2::new(ui.available_width(), 54.0), if enabled { Sense::click() } else { Sense::hover() });
    let lit = enabled && (answer.hovered() || answer.has_focus());
    let fill = match (main, enabled, lit) {
        (true, true, true) => LIGHT,
        (true, true, false) => PURPLE,
        (_, _, true) => Color32::from_rgb(0x26, 0x22, 0x36),
        _ => PANEL,
    };
    let ink = if !enabled { Color32::from_rgb(0x6d, 0x68, 0x7c) } else if main { BACK } else { Color32::WHITE };
    ui.painter().rect_filled(rect, CornerRadius::same(14), fill);
    ui.painter().text(rect.center(), Align2::CENTER_CENTER, text, bold(18.0), ink);
    answer.widget_info(|| egui::WidgetInfo::labeled(egui::WidgetType::Button, enabled, text));
    if enabled { answer.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() } else { false }
}

fn link(ui: &mut egui::Ui, text: &str) -> bool {
    ui.add(egui::Label::new(RichText::new(text).size(14.0).color(LIGHT).underline()).sense(Sense::click())).on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
}

fn heading(ui: &mut egui::Ui, text: &str) {
    ui.add(egui::Label::new(RichText::new(text).font(bold(34.0)).color(Color32::WHITE)).wrap());
}

fn body(ui: &mut egui::Ui, text: &str) {
    ui.add(egui::Label::new(RichText::new(text).size(16.0).line_height(Some(23.0)).color(SOFT)).wrap());
}

fn steps(ui: &mut egui::Ui, list: &[&str]) {
    for (i, text) in list.iter().enumerate() {
        ui.horizontal(|ui| {
            let (rect, _) = ui.allocate_exact_size(Vec2::splat(30.0), Sense::hover());
            ui.painter().circle_filled(rect.center(), 15.0, PURPLE);
            ui.painter().text(rect.center(), Align2::CENTER_CENTER, i + 1, bold(15.0), BACK);
            ui.add_space(4.0);
            ui.add(egui::Label::new(RichText::new(*text).size(16.0).color(Color32::WHITE)).wrap());
        });
        ui.add_space(8.0);
    }
}

impl eframe::App for App {
    fn update(&mut self, ctx: &egui::Context, _: &mut eframe::Frame) {
        self.listen();
        let frame = egui::Frame::new().fill(BACK).inner_margin(32);
        egui::CentralPanel::default().frame(frame).show(ctx, |ui| {
            ui.horizontal(|ui| {
                ui.add(egui::Image::new(&self.icon).fit_to_exact_size(Vec2::splat(44.0)));
                ui.add_space(4.0);
                ui.label(RichText::new("Brokken Client").font(bold(20.0)).color(Color32::WHITE));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| ui.label(RichText::new(concat!("Version ", env!("CARGO_PKG_VERSION"))).size(14.0).color(SOFT)));
            });
            ui.add_space(26.0);
            match &self.page {
                Page::Start => {
                    heading(ui, "Install Brokken Client");
                    ui.add_space(8.0);
                    body(ui, "Over 300 modules for Minecraft 26.4.1. This adds the mod, Fabric and Fabric API to your game. Your worlds and settings stay as they are.");
                    ui.add_space(18.0);
                    let official = self.folder.as_deref().is_some_and(install::is_official);
                    egui::Frame::new().fill(PANEL).corner_radius(14).inner_margin(16).show(ui, |ui| {
                        ui.set_width(ui.available_width());
                        match &self.folder {
                            Some(folder) => {
                                ui.label(RichText::new(if official { "Minecraft Launcher found" } else { "Installing into this folder" }).font(bold(16.0)).color(Color32::WHITE));
                                ui.add(egui::Label::new(RichText::new(folder.display().to_string()).size(13.5).color(SOFT)).truncate());
                                if !official {
                                    ui.add_space(4.0);
                                    ui.add(egui::Label::new(RichText::new("Make sure this instance uses Fabric for Minecraft 26.4.1.").size(13.5).color(LIGHT)).wrap());
                                }
                            }
                            None => {
                                ui.label(RichText::new("Minecraft wasn't found").font(bold(16.0)).color(Color32::WHITE));
                                ui.add(egui::Label::new(RichText::new("Open the Minecraft Launcher once, or choose your instance's folder below.").size(13.5).color(SOFT)).wrap());
                            }
                        }
                        ui.add_space(4.0);
                        if link(ui, "Using another launcher? Choose its folder") {
                            if let Some(folder) = rfd::FileDialog::new().set_title("Choose the instance's Minecraft folder").pick_folder() {
                                self.folder = Some(folder);
                                self.error = None;
                            }
                        }
                    });
                    ui.add_space(16.0);
                    match &self.error {
                        Some(error) => ui.add(egui::Label::new(RichText::new(error).size(15.0).color(RED)).wrap()),
                        None => ui.label(RichText::new("Close Minecraft and its launcher first.").size(15.0).color(SOFT)),
                    };
                    ui.add_space(10.0);
                    let again = if self.error.is_some() { "Try again" } else { "Install" };
                    if button(ui, again, true, self.folder.is_some()) {
                        self.start(ctx);
                    }
                }
                Page::Working(text, part) => {
                    let (text, part) = (text.clone(), *part);
                    heading(ui, "Installing");
                    ui.add_space(8.0);
                    body(ui, &text);
                    ui.add_space(20.0);
                    let (rect, _) = ui.allocate_exact_size(Vec2::new(ui.available_width(), 12.0), Sense::hover());
                    ui.painter().rect_filled(rect, CornerRadius::same(6), PANEL);
                    let shown = ctx.animate_value_with_time(egui::Id::new("bar"), part, 0.4);
                    ui.painter().rect_filled(Rect::from_min_size(rect.min, Vec2::new(rect.width() * shown.max(0.03), 12.0)), CornerRadius::same(6), PURPLE);
                }
                Page::Done => {
                    heading(ui, "You're ready to play");
                    ui.add_space(16.0);
                    let official = self.folder.as_deref().is_some_and(install::is_official);
                    let first = if official { "Open the Minecraft Launcher, pick Brokken Client and press Play." } else { "Start this instance in your launcher." };
                    steps(ui, &[first, "Join a world and press Right Shift.", "Paste the code from your Payhip receipt and sign in. You only do this once."]);
                    ui.add_space(12.0);
                    if button(ui, "Close", true, true) {
                        ctx.send_viewport_cmd(egui::ViewportCommand::Close);
                    }
                    ui.add_space(6.0);
                    if button(ui, "Get help on Discord", false, true) {
                        ctx.open_url(egui::OpenUrl::new_tab("https://discord.gg/zemCc842MX"));
                    }
                }
                Page::Removed(found) => {
                    heading(ui, if *found { "Brokken Client is removed" } else { "Nothing to remove" });
                    ui.add_space(8.0);
                    body(ui, if *found { "Your worlds, Fabric and Fabric API are still there." } else { "Brokken Client isn't installed in this folder." });
                    ui.add_space(20.0);
                    if button(ui, "Back", false, true) {
                        self.page = Page::Start;
                    }
                }
            }
            ui.with_layout(egui::Layout::bottom_up(egui::Align::Min), |ui| {
                ui.horizontal(|ui| {
                    if link(ui, "Open source, GPL-3.0") {
                        ctx.open_url(egui::OpenUrl::new_tab("https://github.com/jacksbrickstore-source/brokken-client-utility"));
                    }
                    if matches!(self.page, Page::Start) && self.folder.is_some() {
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if link(ui, "Remove Brokken Client") {
                                match install::remove(self.folder.as_deref().unwrap()) {
                                    Ok(found) => self.page = Page::Removed(found),
                                    Err(error) => self.error = Some(error),
                                }
                            }
                        });
                    }
                });
                ui.add_space(8.0);
                let line = ui.available_rect_before_wrap();
                ui.painter().hline(line.x_range(), line.bottom(), Stroke::new(1.0_f32, PANEL));
            });
        });
    }
}

/// Used when the computer can't draw the window: the same install, with plain message boxes.
fn plain() {
    let ask = |text: &str, buttons| rfd::MessageDialog::new().set_title("Brokken Client").set_description(text).set_buttons(buttons).show();
    let Some(folder) = install::default_folder().filter(|f| f.is_dir()).or_else(|| rfd::FileDialog::new().set_title("Choose your Minecraft folder").pick_folder()) else { return };
    if ask("Install Brokken Client for Minecraft 26.4.1? Close Minecraft and its launcher first.", rfd::MessageButtons::OkCancel) != rfd::MessageDialogResult::Ok {
        return;
    }
    let end = install::payload().and_then(|data| install::install(&folder, &data, &|_, _| ()));
    let text = end.err().unwrap_or_else(|| "Brokken Client is installed. Open the Minecraft Launcher, pick Brokken Client and press Play. Then join a world, press Right Shift and enter your code.".into());
    ask(&text, rfd::MessageButtons::Ok);
}

fn main() {
    // For testing: --install <folder> and --remove <folder> work without a window
    let args: Vec<String> = std::env::args().collect();
    if let [_, what, folder] = &args[..] {
        let folder = PathBuf::from(folder);
        let end = match what.as_str() {
            "--install" => install::payload().and_then(|data| install::install(&folder, &data, &|text, _| println!("{text}"))),
            "--remove" => install::remove(&folder).map(|_| ()),
            _ => Err("Unknown option".into()),
        };
        if let Err(error) = end {
            eprintln!("{error}");
            std::process::exit(1);
        }
        return;
    }
    let image = image::load_from_memory(include_bytes!("../assets/profile.png")).unwrap().to_rgba8();
    let icon = egui::IconData { width: image.width(), height: image.height(), rgba: image.into_raw() };
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default().with_inner_size([520.0, 560.0]).with_resizable(false).with_maximize_button(false).with_icon(icon),
        centered: true,
        ..Default::default()
    };
    if eframe::run_native("Brokken Client Installer", options, Box::new(|cc| Ok(Box::new(App::new(cc))))).is_err() {
        plain();
    }
}
