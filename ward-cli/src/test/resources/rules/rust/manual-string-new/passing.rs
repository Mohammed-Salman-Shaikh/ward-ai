pub fn empty() -> String {
    String::new()
}

pub fn boxed() -> Box<str> {
    "".into()
}

pub fn shared() -> std::sync::Arc<str> {
    let name: std::sync::Arc<str> = "".into();
    name
}
