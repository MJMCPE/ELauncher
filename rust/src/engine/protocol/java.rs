//! Standard Minecraft Java Edition 1.8.8 protocol adapter.
//!
//! Protocol 47 is the target. Packet encoding, state transitions, encryption,
//! compression, and login are intentionally not implemented yet.

use super::{ProtocolAdapter, ProtocolInfo, ProtocolTarget};

pub struct Java188Adapter;

impl ProtocolAdapter for Java188Adapter {
    fn info(&self) -> ProtocolInfo {
        ProtocolInfo {
            target: ProtocolTarget::JavaEdition188,
            minecraft_version: "1.8.8",
            protocol_number: 47,
            transport: "TCP",
        }
    }

    fn validate_server_address(&self, address: &str) -> Result<(), &'static str> {
        if address.trim().is_empty() {
            return Err("Server address is empty");
        }
        Ok(())
    }
}
