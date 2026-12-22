//! Java Edition 1.8.8 block ID definitions used by the initial world model.
//! These legacy numeric IDs are for protocol-47-era block states.

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
#[repr(u8)]
pub enum BlockId {
    Air = 0,
    Stone = 1,
    Grass = 2,
    Dirt = 3,
    Cobblestone = 4,
    Planks = 5,
    Bedrock = 7,
    Water = 9,
    Lava = 11,
    Sand = 12,
    Gravel = 13,
    Log = 17,
    Leaves = 18,
    Glass = 20,
    Wool = 35,
}

impl BlockId {
    pub fn from_legacy_id(id: u8) -> Option<Self> {
        Some(match id {
            0 => Self::Air, 1 => Self::Stone, 2 => Self::Grass,
            3 => Self::Dirt, 4 => Self::Cobblestone, 5 => Self::Planks,
            7 => Self::Bedrock, 9 => Self::Water, 11 => Self::Lava,
            12 => Self::Sand, 13 => Self::Gravel, 17 => Self::Log,
            18 => Self::Leaves, 20 => Self::Glass, 35 => Self::Wool,
            _ => return None,
        })
    }

    pub fn is_solid(self) -> bool {
        !matches!(self, Self::Air | Self::Water | Self::Lava)
    }
}

#[cfg(test)]
mod tests {
    use super::BlockId;
    #[test]
    fn legacy_ids_round_trip() {
        for id in [0, 1, 2, 3, 4, 5, 7, 9, 11, 12, 13, 17, 18, 20, 35] {
            assert_eq!(BlockId::from_legacy_id(id).map(|b| b as u8), Some(id));
        }
        assert_eq!(BlockId::from_legacy_id(255), None);
    }
    #[test]
    fn liquids_and_air_are_not_solid() {
        assert!(!BlockId::Air.is_solid());
        assert!(!BlockId::Water.is_solid());
        assert!(BlockId::Stone.is_solid());
    }
}
