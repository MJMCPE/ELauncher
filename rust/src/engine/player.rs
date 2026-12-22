//! Initial first-person player state and fixed-step movement integration.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Vec3 { pub x: f32, pub y: f32, pub z: f32 }

#[derive(Clone, Debug)]
pub struct Player {
    pub position: Vec3,
    pub velocity: Vec3,
    pub yaw: f32,
    pub pitch: f32,
    pub on_ground: bool,
}

impl Default for Player {
    fn default() -> Self {
        Self { position: Vec3 { x: 0.0, y: 64.0, z: 0.0 }, velocity: Vec3::default(), yaw: 0.0, pitch: 0.0, on_ground: false }
    }
}

impl Player {
    pub fn look(&mut self, yaw_delta: f32, pitch_delta: f32) {
        self.yaw = (self.yaw + yaw_delta).rem_euclid(std::f32::consts::TAU);
        self.pitch = (self.pitch + pitch_delta).clamp(-1.5533, 1.5533);
    }

    /// Integrate gravity and horizontal input. Collision resolution is a later step.
    pub fn tick(&mut self, forward: f32, strafe: f32, jump: bool, dt: f32) {
        let dt = dt.clamp(0.0, 0.05);
        let forward = forward.clamp(-1.0, 1.0);
        let strafe = strafe.clamp(-1.0, 1.0);
        let (sin_yaw, cos_yaw) = self.yaw.sin_cos();
        let speed = 4.317;
        self.velocity.x = (forward * sin_yaw + strafe * cos_yaw) * speed;
        self.velocity.z = (forward * cos_yaw - strafe * sin_yaw) * speed;
        if jump && self.on_ground {
            self.velocity.y = 8.0;
            self.on_ground = false;
        }
        self.velocity.y -= 32.0 * dt;
        self.position.x += self.velocity.x * dt;
        self.position.y += self.velocity.y * dt;
        self.position.z += self.velocity.z * dt;
    }
}

#[cfg(test)]
mod tests {
    use super::Player;
    #[test]
    fn look_clamps_pitch() {
        let mut player = Player::default();
        player.look(1.0, 9.0);
        assert!(player.pitch < 1.56 && player.pitch > 1.55);
    }
    #[test]
    fn gravity_changes_vertical_velocity() {
        let mut player = Player::default();
        player.tick(0.0, 0.0, false, 0.05);
        assert!(player.velocity.y < 0.0);
    }
    #[test]
    fn jump_requires_ground_contact() {
        let mut player = Player::default();
        player.tick(0.0, 0.0, true, 0.05);
        assert!(player.velocity.y < 0.0);
        player.on_ground = true;
        player.tick(0.0, 0.0, true, 0.05);
        assert!(player.velocity.y > 0.0);
    }
}
