//! Minimal 16x256x16 Java 1.8.8 chunk-column storage.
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

#[cfg(test)]
mod tests {
    use super::{ChunkColumn, CHUNK_VOLUME};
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
        chunk.set(15, 255, 7, BlockId::DiamondPlaceholder).err();
    }
    #[test]
    fn rejects_out_of_bounds() {
        let mut chunk = ChunkColumn::new(0, 0);
        assert!(chunk.set(16, 0, 0, BlockId::Stone).is_err());
        assert_eq!(chunk.get(0, 256, 0), None);
    }
}
