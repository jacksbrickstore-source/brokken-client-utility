fn main() {
    println!("cargo:rerun-if-changed=assets");
    #[cfg(windows)]
    {
        // The icon and the details Windows shows for the .exe
        let mut res = winresource::WindowsResource::new();
        res.set_icon("assets/icon.ico");
        res.set("ProductName", "Brokken Client");
        res.set("FileDescription", "Brokken Client Installer");
        res.set("LegalCopyright", "GPL-3.0, source included");
        res.compile().expect("icon");
    }
}
