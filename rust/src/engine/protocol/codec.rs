//! Minecraft Java Edition 1.8.8 packet primitives.
//! Implements the VarInt and packet-length framing used by protocol 47.
//! Socket transport and higher-level handshake/login packets are separate.

/// Maximum accepted inbound frame size (2 MiB) to avoid unbounded allocations.
pub const MAX_PACKET_SIZE: usize = 2 * 1024 * 1024;

/// Encode a signed Minecraft VarInt using its 32-bit two's-complement representation.
pub fn encode_varint(value: i32) -> Vec<u8> {
    let mut value = value as u32;
    let mut out = Vec::with_capacity(5);
    loop {
        if value & !0x7F == 0 {
            out.push(value as u8);
            return out;
        }
        out.push(((value & 0x7F) | 0x80) as u8);
        value >>= 7;
    }
}

/// Decode a VarInt. Returns Ok(None) when more bytes are required.
pub fn decode_varint(input: &[u8]) -> Result<Option<(i32, usize)>, &'static str> {
    let mut result = 0u32;
    for index in 0..5 {
        let byte = match input.get(index) {
            Some(byte) => *byte,
            None => return Ok(None),
        };
        if index == 4 && byte & 0xF0 != 0 {
            return Err("VarInt exceeds 32 bits");
        }
        result |= ((byte & 0x7F) as u32) << (index * 7);
        if byte & 0x80 == 0 {
            return Ok(Some((result as i32, index + 1)));
        }
    }
    Err("VarInt is longer than five bytes")
}

/// Frame a packet as VarInt(length) + VarInt(packet ID) + payload.
pub fn frame_packet(packet_id: i32, payload: &[u8]) -> Result<Vec<u8>, &'static str> {
    if packet_id < 0 {
        return Err("Packet ID cannot be negative");
    }
    let mut body = encode_varint(packet_id);
    body.extend_from_slice(payload);
    if body.len() > MAX_PACKET_SIZE {
        return Err("Packet exceeds maximum frame size");
    }
    let mut frame = encode_varint(body.len() as i32);
    frame.extend_from_slice(&body);
    Ok(frame)
}

/// Decode one complete packet frame.
/// Returns Ok(None) for an incomplete frame; payload borrows from input.
pub fn decode_frame(input: &[u8]) -> Result<Option<(i32, &[u8], usize)>, &'static str> {
    let (frame_len, prefix_len) = match decode_varint(input)? {
        Some(value) => value,
        None => return Ok(None),
    };
    if frame_len < 1 {
        return Err("Packet frame is empty");
    }
    let frame_len = frame_len as usize;
    if frame_len > MAX_PACKET_SIZE {
        return Err("Packet exceeds maximum frame size");
    }
    let total_len = prefix_len + frame_len;
    if input.len() < total_len {
        return Ok(None);
    }
    let body = &input[prefix_len..total_len];
    let (packet_id, id_len) = match decode_varint(body)? {
        Some(value) => value,
        None => return Err("Packet ID is incomplete inside a complete frame"),
    };
    if packet_id < 0 {
        return Err("Packet ID cannot be negative");
    }
    Ok(Some((packet_id, &body[id_len..], total_len)))
}

#[cfg(test)]
mod tests {
    use super::{decode_frame, decode_varint, encode_varint, frame_packet};

    #[test]
    fn varint_round_trip_boundaries() {
        for value in [0, 1, 127, 128, 255, 2_097_151, i32::MAX, -1, i32::MIN] {
            let encoded = encode_varint(value);
            assert_eq!(decode_varint(&encoded).unwrap(), Some((value, encoded.len())));
        }
    }

    #[test]
    fn incomplete_varint_waits_for_more_data() {
        assert_eq!(decode_varint(&[0x80]).unwrap(), None);
    }

    #[test]
    fn rejects_overlong_varint() {
        assert!(decode_varint(&[0x80, 0x80, 0x80, 0x80, 0x80]).is_err());
        assert!(decode_varint(&[0xFF, 0xFF, 0xFF, 0xFF, 0x7F]).is_err());
    }

    #[test]
    fn packet_frame_round_trip() {
        let frame = frame_packet(0x00, &[0x01, 0x02, 0x03]).unwrap();
        let decoded = decode_frame(&frame).unwrap().unwrap();
        assert_eq!(decoded.0, 0);
        assert_eq!(decoded.1, &[0x01, 0x02, 0x03]);
        assert_eq!(decoded.2, frame.len());
    }

    #[test]
    fn incomplete_frame_waits_for_more_data() {
        let frame = frame_packet(0x00, &[1, 2, 3]).unwrap();
        assert_eq!(decode_frame(&frame[..2]).unwrap(), None);
    }
}
