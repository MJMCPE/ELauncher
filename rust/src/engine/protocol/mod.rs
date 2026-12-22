//! Protocol compatibility layer.
//!
//! The shared game engine must not assume that every server uses the same
//! connection transport. Java Edition 1.8.8 and Eaglercraft-compatible
//! gateways can share game concepts while requiring different handshakes,
//! framing, authentication, and transport adapters.

pub mod eaglercraft;
pub mod java;

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub enum ProtocolTarget {
    JavaEdition188,
    Eaglercraft188,
}

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub struct ProtocolInfo {
    pub target: ProtocolTarget,
    pub minecraft_version: &'static str,
    pub protocol_number: u32,
    pub transport: &'static str,
}

pub trait ProtocolAdapter {
    fn info(&self) -> ProtocolInfo;
    fn validate_server_address(&self, address: &str) -> Result<(), &'static str>;
}
