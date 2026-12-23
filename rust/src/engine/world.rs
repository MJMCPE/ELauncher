//! Java Edition 1.8.8 chunk-column storage and deterministic test terrain.
use super::block::BlockId;

pub const CHUNK_WIDTH: usize = 16;
pub const WORLD_HEIGHT: usize = 256;
pub const CHUNK_VOLUME: usize = CHUNK_WIDTH * WORLD_HEIGHT * CHUNK_WIDTH;

#[derive(Clone, Copy, Debug, Default, Eq, PartialEq)]
pub struct BlockPos { pub x: i32, pub y: i32, pub z: i32 }

#[derive(Clone, Debug)]
pub struct ChunkColumn {
    pub chunk_x: i32,
    pub chunk_z: i32,
    blocks: Vec<u8>,
}

impl ChunkColumn {
    pub fn new(chunk_x: i32, chunk_z: i32) -> Self {
        Self { chunk_x, chunk_z, blocks: vec![BlockId::Air as u8; CHUNK_VOLUME] }
    }

    fn index(x: usize, y: usize, z: usize) -> usize {
        (y * CHUNK_WIDTH + z) * CHUNK_WIDTH + x
    }

    pub fn get(&self, x: usize, y: usize, z: usize) -> Option<BlockId> {
        if x >= CHUNK_WIDTH || y >= WORLD_HEIGHT || z >= CHUNK_WIDTH { return None; }
        BlockId::from_legacy_id(self.blocks[Self::index(x, y, z)])
    }

    pub fn set(&mut self, x: usize, y: usize, z: usize, block: BlockId) -> Result<(), &'static str> {
        if x >= CHUNK_WIDTH || y >= WORLD_HEIGHT || z >= CHUNK_WIDTH {
            return Err("Block position is outside this chunk column");
        }
        self.blocks[Self::index(x, y, z)] = block as u8;
        Ok(())
    }

    pub fn blocks(&self) -> &[u8] { &self.blocks }
}

/// Small deterministic landscape used to test the chunk renderer.
/// This is a development generator, not Minecraft's vanilla noise generator.
pub fn generate_test_chunk(chunk_x: i32, chunk_z: i32) -> ChunkColumn {
    let mut chunk = ChunkColumn::new(chunk_x, chunk_z);
    for z in 0..CHUNK_WIDTH {
        for x in 0..CHUNK_WIDTH {
            let wx = x as i32 + chunk_x * CHUNK_WIDTH as i32;
            let wz = z as i32 + chunk_z * CHUNK_WIDTH as i32;
            let wave = ((wx as f32 * 0.52).sin() * 1.2
                + (wz as f32 * 0.41).cos() * 1.0
                + ((wx * 3 + wz * 5).rem_euclid(4)) as f32 * 0.22).round() as i32;
            let height = (4 + wave).clamp(2, 8) as usize;
            for y in 0..height.saturating_sub(3) {
                let _ = chunk.set(x, y, z, BlockId::Stone);
            }
            let dirt_start = height.saturating_sub(3);
            for y in dirt_start..height.saturating_sub(1) {
                let _ = chunk.set(x, y, z, BlockId::Dirt);
            }
            let _ = chunk.set(x, height - 1, z, BlockId::Grass);
        }
    }
    chunk
}

#[cfg(test)]
mod tests {
    use super::{generate_test_chunk, ChunkColumn, CHUNK_VOLUME};
    use crate::engine::block::BlockId;

    #[test]
    fn chunk_starts_filled_with_air() {
        let chunk = ChunkColumn::new(-2, 4);
        assert_eq!(chunk.blocks().len(), CHUNK_VOLUME);
        assert_eq!(chunk.get(0, 0, 0), Some(BlockId::Air));
    }

    #[test]
    fn block_coordinates_round_trip() {
        let mut chunk = ChunkColumn::new(0, 0);
        assert!(chunk.set(15, 255, 7, BlockId::Stone).is_ok());
        assert_eq!(chunk.get(15, 255, 7), Some(BlockId::Stone));
    }

    #[test]
    fn rejects_out_of_bounds() {
        let mut chunk = ChunkColumn::new(0, 0);
        assert!(chunk.set(16, 0, 0, BlockId::Stone).is_err());
        assert_eq!(chunk.get(0, 256, 0), None);
    }

    #[test]
    fn test_generator_creates_grass_dirt_and_stone() {
        let chunk = generate_test_chunk(0, 0);
        let mut found_grass = false;
        let mut found_dirt = false;
        let mut found_stone = false;
        for block in chunk.blocks() {
            match BlockId::from_legacy_id(*block) {
                Some(BlockId::Grass) => found_grass = true,
                Some(BlockId::Dirt) => found_dirt = true,
                Some(BlockId::Stone) => found_stone = true,
                _ => {}
            }
        }
        assert!(found_grass && found_dirt && found_stone);
    }
}
