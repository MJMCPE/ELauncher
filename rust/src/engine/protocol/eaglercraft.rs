//! Eaglercraft 1.8.8 compatibility adapter.
//!
//! Eaglercraft gateways may use WebSocket-based transport and Eagler-specific
//! handshake/authentication behavior. This adapter is kept separate from the
//! standard Java TCP adapter. No Eaglercraft connection is implemented yet.

use super::{ProtocolAdapter, ProtocolInfo, ProtocolTarget};

pub struct Eaglercraft188Adapter;

impl ProtocolAdapter for Eaglercraft188Adapter {
    fn info(&self) -> ProtocolInfo {
        ProtocolInfo {
            target: ProtocolTarget::Eaglercraft188,
            minecraft_version: "1.8.8",
            protocol_number: 47,
            transport: "WebSocket gateway (implementation pending)",
        }
    }

    fn validate_server_address(&self, address: &str) -> Result<(), &'static str> {
        let value = address.trim();
        if value.is_empty() {
            return Err("Server address is empty");
        }
        if !(value.starts_with("ws://") || value.starts_with("wss://")) {
            return Err("Eaglercraft gateway address must use ws:// or wss://");
        }
        Ok(())
    }
}
