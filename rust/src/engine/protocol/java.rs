//! Standard Minecraft Java Edition 1.8.8 server address handling.
//! Protocol 47 over ordinary TCP. Packet framing, status ping, login,
//! encryption, compression and play packets are subsequent implementation steps.

use super::{ProtocolAdapter, ProtocolInfo};

pub struct Java188Adapter;

#[derive(Clone, Debug, Eq, PartialEq)]
pub struct JavaServerAddress {
    pub host: String,
    pub port: u16,
}

impl JavaServerAddress {
    /// Parse host, host:port, [IPv6], or [IPv6]:port. Defaults to 25565.
    pub fn parse(address: &str) -> Result<Self, &'static str> {
        let value = address.trim();
        if value.is_empty() { return Err("Server address is empty"); }
        if value.contains("://") || value.contains('/') || value.contains(' ') {
            return Err("Enter a Java server address, not a URL");
        }
        let (host, port_text) = if value.starts_with('[') {
            let end = value.find(']').ok_or("Invalid IPv6 address")?;
            let host = &value[1..end];
            if host.is_empty() { return Err("Server host is empty"); }
            let suffix = &value[end + 1..];
            if suffix.is_empty() { (host, None) }
            else if suffix.starts_with(':') && suffix.len() > 1 { (host, Some(&suffix[1..])) }
            else { return Err("Invalid server port format"); }
        } else {
            match value.rsplit_once(':') {
                Some((host, port)) if !host.contains(':') => (host, Some(port)),
                Some(_) => return Err("IPv6 addresses must use brackets"),
                None => (value, None),
            }
        };
        if host.is_empty() { return Err("Server host is empty"); }
        let port = match port_text {
            Some(raw) => {
                let parsed = raw.parse::<u16>().map_err(|_| "Port must be between 1 and 65535")?;
                if parsed == 0 { return Err("Port must be between 1 and 65535"); }
                parsed
            }
            None => 25565,
        };
        Ok(Self { host: host.to_string(), port })
    }
}

impl ProtocolAdapter for Java188Adapter {
    fn info(&self) -> ProtocolInfo {
        ProtocolInfo { minecraft_version: "1.8.8", protocol_number: 47, transport: "TCP" }
    }
    fn validate_server_address(&self, address: &str) -> Result<(), &'static str> {
        JavaServerAddress::parse(address).map(|_| ())
    }
}

#[cfg(test)]
mod tests {
    use super::JavaServerAddress;
    #[test]
    fn parses_default_port() {
        assert_eq!(JavaServerAddress::parse("play.example.net").unwrap(), JavaServerAddress { host: "play.example.net".to_string(), port: 25565 });
    }
    #[test]
    fn parses_explicit_port() {
        assert_eq!(JavaServerAddress::parse("127.0.0.1:25570").unwrap(), JavaServerAddress { host: "127.0.0.1".to_string(), port: 25570 });
    }
    #[test]
    fn parses_bracketed_ipv6() {
        assert_eq!(JavaServerAddress::parse("[::1]:25565").unwrap(), JavaServerAddress { host: "::1".to_string(), port: 25565 });
    }
    #[test]
    fn rejects_urls_and_invalid_ports() {
        assert!(JavaServerAddress::parse("wss://example.net").is_err());
        assert!(JavaServerAddress::parse("example.net:0").is_err());
        assert!(JavaServerAddress::parse("example.net:abc").is_err());
    }
}
