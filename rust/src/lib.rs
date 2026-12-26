//! The modules of Brokken Client Utility, built on Meteor Client and Wurst Client. GPL-3.0-only.
//!
//! * [`api`] is what you write modules with.
//! * [`modules`] holds the modules, one file each, and the list of all of them.
//! * [`ffi`] talks to Java. You should not need to touch it to write a module.

pub mod api;
pub mod ffi;
pub mod modules;
