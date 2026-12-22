//! Standard Minecraft Java Edition 1.8.8 protocol support.
//! Multiplayer targets ordinary Java servers using protocol 47 over TCP.

pub mod codec;
pub mod java;
pub mod status;

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub struct ProtocolInfo {
    pub minecraft_version: &'static str,
    pub protocol_number: u32,
    pub transport: &'static str,
}

pub trait ProtocolAdapter {
    fn info(&self) -> ProtocolInfo;
    fn validate_server_address(&self, address: &str) -> Result<(), &'static str>;
}
