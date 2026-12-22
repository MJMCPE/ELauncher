//! Java Edition 1.8.8 server-list status ping over ordinary TCP.
//! This is the first real network milestone; it does not log a player in.

use std::io::{Read, Write};
use std::net::{TcpStream, ToSocketAddrs};
use std::time::Duration;

use super::codec::{decode_varint, encode_varint, frame_packet};
use super::java::JavaServerAddress;

const PROTOCOL_VERSION: i32 = 47;
const MAX_STATUS_BYTES: usize = 1024 * 1024;

/// Connects to a Java server, performs the protocol-47 status handshake,
/// and returns the raw JSON status response.
pub fn ping_server(address: &str, timeout: Duration) -> Result<String, String> {
    let parsed = JavaServerAddress::parse(address).map_err(str::to_string)?;
    let socket_address = if parsed.host.contains(':') {
        format!("[{}]:{}", parsed.host, parsed.port)
    } else {
        format!("{}:{}", parsed.host, parsed.port)
    };
    let addresses = socket_address
        .to_socket_addrs()
        .map_err(|error| format!("DNS lookup failed: {}", error))?
        .collect::<Vec<_>>();

    if addresses.is_empty() {
        return Err("Server hostname did not resolve to an address".to_string());
    }

    let mut last_error = String::from("Connection failed");
    let mut stream = None;
    for target in addresses {
        match TcpStream::connect_timeout(&target, timeout) {
            Ok(connection) => {
                stream = Some(connection);
                break;
            }
            Err(error) => last_error = format!("TCP connection failed: {}", error),
        }
    }
    let mut stream = stream.ok_or(last_error)?;
    stream.set_read_timeout(Some(timeout))
        .map_err(|error| format!("Could not set read timeout: {}", error))?;
    stream.set_write_timeout(Some(timeout))
        .map_err(|error| format!("Could not set write timeout: {}", error))?;

    // Handshake: protocol 47, server host, server port, next state = status.
    let mut handshake = encode_varint(PROTOCOL_VERSION);
    write_protocol_string(&mut handshake, &parsed.host)?;
    handshake.extend_from_slice(&parsed.port.to_be_bytes());
    handshake.extend_from_slice(&encode_varint(1));
    stream.write_all(&frame_packet(0, &handshake).map_err(str::to_string)?)
        .map_err(|error| format!("Could not send handshake: {}", error))?;

    // Status Request packet (ID 0, empty payload).
    stream.write_all(&frame_packet(0, &[]).map_err(str::to_string)?)
        .map_err(|error| format!("Could not send status request: {}", error))?;

    let (packet_id, payload) = read_packet(&mut stream)?;
    if packet_id != 0 {
        return Err(format!("Expected status response packet 0, received {}", packet_id));
    }
    let (json_length, prefix_length) = decode_varint(&payload)
        .map_err(str::to_string)?
        .ok_or_else(|| "Status response string length is incomplete".to_string())?;
    if json_length < 0 || json_length as usize > MAX_STATUS_BYTES {
        return Err("Status response has an invalid or oversized JSON length".to_string());
    }
    let end = prefix_length + json_length as usize;
    if payload.len() < end {
        return Err("Status response JSON is incomplete".to_string());
    }
    String::from_utf8(payload[prefix_length..end].to_vec())
        .map_err(|_| "Status response is not valid UTF-8".to_string())
}

fn write_protocol_string(output: &mut Vec<u8>, value: &str) -> Result<(), String> {
    if value.len() > 255 {
        return Err("Server hostname is too long for the handshake".to_string());
    }
    output.extend_from_slice(&encode_varint(value.len() as i32));
    output.extend_from_slice(value.as_bytes());
    Ok(())
}

fn read_packet(stream: &mut TcpStream) -> Result<(i32, Vec<u8>), String> {
    let mut length_bytes = Vec::with_capacity(5);
    loop {
        let mut byte = [0u8; 1];
        stream.read_exact(&mut byte)
            .map_err(|error| format!("Could not read packet length: {}", error))?;
        length_bytes.push(byte[0]);
        match decode_varint(&length_bytes).map_err(str::to_string)? {
            Some((length, _)) => {
                if length < 1 || length as usize > MAX_STATUS_BYTES {
                    return Err("Server sent an invalid or oversized packet".to_string());
                }
                let mut body = vec![0u8; length as usize];
                stream.read_exact(&mut body)
                    .map_err(|error| format!("Could not read status packet: {}", error))?;
                let (packet_id, id_length) = decode_varint(&body)
                    .map_err(str::to_string)?
                    .ok_or_else(|| "Server packet ID is incomplete".to_string())?;
                return Ok((packet_id, body[id_length..].to_vec()));
            }
            None => continue,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::write_protocol_string;
    use crate::engine::protocol::codec::decode_varint;

    #[test]
    fn writes_minecraft_string_with_varint_length() {
        let mut bytes = Vec::new();
        write_protocol_string(&mut bytes, "abc").unwrap();
        assert_eq!(decode_varint(&bytes).unwrap(), Some((3, 1)));
        assert_eq!(&bytes[1..], b"abc");
    }

    #[test]
    fn rejects_oversized_handshake_hostname() {
        let mut bytes = Vec::new();
        assert!(write_protocol_string(&mut bytes, &"a".repeat(256)).is_err());
    }
}
