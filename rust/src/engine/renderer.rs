use std::ffi::{c_char, c_void, CString};
use std::ptr;

#[link(name = "EGL")]
extern "C" {
    fn eglGetProcAddress(procname: *const c_char) -> *const c_void;
}

static mut PROGRAM: u32 = 0;
static mut VBO: u32 = 0;
static mut TEXTURE: u32 = 0;
static mut VERTEX_COUNT: i32 = 0;
static mut READY: bool = false;
static mut FRAME: f32 = 0.0;
static mut PITCH: f32 = -0.18;
static mut ZOOM: f32 = 1.0;
static mut ASPECT: f32 = 1.0;

// Vertex layout: position.xyz + atlas uv.
fn push_quad(out: &mut Vec<f32>, points: [[f32; 3]; 4], tile: usize) {
    let order = [0usize, 1, 2, 0, 2, 3];
    let inset_u = 0.5 / 64.0;
    let inset_v = 0.5 / 16.0;
    let u0 = tile as f32 / 4.0 + inset_u;
    let u1 = (tile as f32 + 1.0) / 4.0 - inset_u;
    let v0 = inset_v;
    let v1 = 1.0 - inset_v;
    let uv = [[u0,v0], [u0,v1], [u1,v1], [u1,v0]];
    for index in order {
        out.extend_from_slice(&points[index]);
        out.extend_from_slice(&uv[index]);
    }
}

fn build_terrain() -> Vec<f32> {
    use crate::engine::block::BlockId;
    use crate::engine::world::{generate_test_chunk, CHUNK_WIDTH, WORLD_HEIGHT};

    const BLOCK: f32 = 0.8;
    let chunk = generate_test_chunk(0, 0);
    let mut vertices = Vec::new();

    for y in 0..WORLD_HEIGHT {
        for z in 0..CHUNK_WIDTH {
            for x in 0..CHUNK_WIDTH {
                let block = match chunk.get(x, y, z) {
                    Some(BlockId::Air) | None => continue,
                    Some(value) => value,
                };
                let x0 = (x as f32 - CHUNK_WIDTH as f32 * 0.5) * BLOCK;
                let x1 = x0 + BLOCK;
                let y0 = y as f32 * BLOCK;
                let y1 = y0 + BLOCK;
                let z0 = (z as f32 - CHUNK_WIDTH as f32 * 0.5) * BLOCK;
                let z1 = z0 + BLOCK;
                let faces = [
                    (0usize, x as isize, y as isize + 1, z as isize,
                        [[x0,y1,z0],[x0,y1,z1],[x1,y1,z1],[x1,y1,z0]]),
                    (1usize, x as isize, y as isize - 1, z as isize,
                        [[x0,y0,z1],[x0,y0,z0],[x1,y0,z0],[x1,y0,z1]]),
                    (2usize, x as isize - 1, y as isize, z as isize,
                        [[x0,y0,z0],[x0,y0,z1],[x0,y1,z1],[x0,y1,z0]]),
                    (2usize, x as isize + 1, y as isize, z as isize,
                        [[x1,y0,z1],[x1,y0,z0],[x1,y1,z0],[x1,y1,z1]]),
                    (2usize, x as isize, y as isize, z as isize - 1,
                        [[x1,y0,z0],[x0,y0,z0],[x0,y1,z0],[x1,y1,z0]]),
                    (2usize, x as isize, y as isize, z as isize + 1,
                        [[x0,y0,z1],[x1,y0,z1],[x1,y1,z1],[x0,y1,z1]]),
                ];
                for (face_kind, nx, ny, nz, points) in faces {
                    let neighbor_solid = if nx < 0 || ny < 0 || nz < 0
                        || nx >= CHUNK_WIDTH as isize
                        || ny >= WORLD_HEIGHT as isize
                        || nz >= CHUNK_WIDTH as isize {
                        false
                    } else {
                        chunk.get(nx as usize, ny as usize, nz as usize)
                            .map(|b| b.is_solid()).unwrap_or(false)
                    };
                    if !neighbor_solid {
                        let tile = match block {
                            BlockId::Grass if face_kind == 0 => 0,
                            BlockId::Grass => 2,
                            BlockId::Dirt => 1,
                            BlockId::Stone => 3,
                            _ => 1,
                        };
                        push_quad(&mut vertices, points, tile);
                    }
                }
            }
        }
    }
    vertices
}

// Build a tiny pixel-art atlas at runtime: grass top, dirt, and grass side.
// This is a development placeholder, not Mojang's original texture artwork.
fn build_texture_atlas() -> Vec<u8> {
    let mut pixels = vec![0u8; 64 * 16 * 4];
    for y in 0..16usize {
        for x in 0..64usize {
            let tile = x / 16;
            let local_x = x % 16;
            let seed = (local_x * 37 + y * 19 + tile * 53 + (local_x * y * 7)) % 17;
            let variation = (seed as i16 - 8) * 2;
            let base: [i16; 3] = match tile {
                0 => [82, 164, 54],
                1 => [126, 84, 49],
                2 if y < 4 => [75, 151, 48],
                2 => [126, 84, 49],
                _ => [120, 120, 120],
            };
            let mut color = [0u8; 4];
            for channel in 0..3 {
                color[channel] = (base[channel] + variation).clamp(0, 255) as u8;
            }
            if tile == 2 && y == 4 {
                color = [67, 119, 42, 255];
            } else {
                color[3] = 255;
            }
            let index = (y * 64 + x) * 4;
            pixels[index..index + 4].copy_from_slice(&color);
        }
    }
    pixels
}

pub fn initialize() -> bool {
    unsafe {
        gl::load_with(|name| {
            let Ok(name) = CString::new(name) else { return ptr::null(); };
            eglGetProcAddress(name.as_ptr())
        });

        let vertex_source = CString::new(
            "#version 300 es\nlayout(location=0) in vec3 position;\nlayout(location=1) in vec2 texCoord;\nuniform mat4 u_mvp;\nout vec2 v_uv;\nvoid main(){gl_Position=u_mvp*vec4(position,1.0);v_uv=texCoord;}"
        ).unwrap();
        let fragment_source = CString::new(
            "#version 300 es\nprecision mediump float;\nin vec2 v_uv;\nuniform sampler2D u_atlas;\nout vec4 color;\nvoid main(){color=texture(u_atlas,v_uv);}"
        ).unwrap();

        let vertex = compile_shader(gl::VERTEX_SHADER, &vertex_source);
        let fragment = compile_shader(gl::FRAGMENT_SHADER, &fragment_source);
        if vertex == 0 || fragment == 0 { READY = false; return false; }

        let program = gl::CreateProgram();
        gl::AttachShader(program, vertex);
        gl::AttachShader(program, fragment);
        gl::LinkProgram(program);
        gl::DeleteShader(vertex);
        gl::DeleteShader(fragment);

        let mut linked = 0;
        gl::GetProgramiv(program, gl::LINK_STATUS, &mut linked);
        if linked == 0 { gl::DeleteProgram(program); READY = false; return false; }

        let terrain = build_terrain();
        let count = (terrain.len() / 5) as i32;
        let mut buffer = 0;
        gl::GenBuffers(1, &mut buffer);
        gl::BindBuffer(gl::ARRAY_BUFFER, buffer);
        gl::BufferData(gl::ARRAY_BUFFER,
            (terrain.len() * std::mem::size_of::<f32>()) as isize,
            terrain.as_ptr() as *const c_void, gl::STATIC_DRAW);

        let atlas = build_texture_atlas();
        let mut texture = 0;
        gl::GenTextures(1, &mut texture);
        gl::BindTexture(gl::TEXTURE_2D, texture);
        gl::TexParameteri(gl::TEXTURE_2D, gl::TEXTURE_MIN_FILTER, gl::NEAREST as i32);
        gl::TexParameteri(gl::TEXTURE_2D, gl::TEXTURE_MAG_FILTER, gl::NEAREST as i32);
        gl::TexParameteri(gl::TEXTURE_2D, gl::TEXTURE_WRAP_S, gl::CLAMP_TO_EDGE as i32);
        gl::TexParameteri(gl::TEXTURE_2D, gl::TEXTURE_WRAP_T, gl::CLAMP_TO_EDGE as i32);
        gl::PixelStorei(gl::UNPACK_ALIGNMENT, 1);
        gl::TexImage2D(
            gl::TEXTURE_2D, 0, gl::RGBA as i32, 64, 16, 0,
            gl::RGBA, gl::UNSIGNED_BYTE, atlas.as_ptr() as *const c_void
        );

        PROGRAM = program;
        VBO = buffer;
        TEXTURE = texture;
        VERTEX_COUNT = count;
        READY = true;
        FRAME = 0.55;
        PITCH = -0.18;
        ZOOM = 1.0;
        gl::Enable(gl::DEPTH_TEST);
        gl::DepthFunc(gl::LEQUAL);
        gl::ClearColor(0.43, 0.68, 0.88, 1.0);
        true
    }
}

unsafe fn compile_shader(kind: u32, source: &CString) -> u32 {
    let shader = gl::CreateShader(kind);
    let source_ptr = source.as_ptr();
    gl::ShaderSource(shader, 1, &source_ptr, ptr::null());
    gl::CompileShader(shader);
    let mut compiled = 0;
    gl::GetShaderiv(shader, gl::COMPILE_STATUS, &mut compiled);
    if compiled == 0 { gl::DeleteShader(shader); return 0; }
    shader
}

fn multiply(a: [f32; 16], b: [f32; 16]) -> [f32; 16] {
    let mut out = [0.0; 16];
    for col in 0..4 {
        for row in 0..4 {
            out[col * 4 + row] =
                a[row] * b[col * 4] +
                a[4 + row] * b[col * 4 + 1] +
                a[8 + row] * b[col * 4 + 2] +
                a[12 + row] * b[col * 4 + 3];
        }
    }
    out
}

fn make_mvp(angle: f32, pitch: f32, zoom: f32, aspect: f32) -> [f32; 16] {
    let (s, c) = pitch.sin_cos();
    let (sy, cy) = (angle * 0.35).sin_cos();
    let rotation_y = [
        cy,0.0,-sy,0.0, 0.0,1.0,0.0,0.0, sy,0.0,cy,0.0, 0.0,0.0,0.0,1.0
    ];
    let rotation_x = [
        1.0,0.0,0.0,0.0, 0.0,c,s,0.0, 0.0,-s,c,0.0, 0.0,0.0,0.0,1.0
    ];
    let model = multiply(rotation_y, rotation_x);
    let near = 0.1;
    let far = 100.0;
    let f = 1.0 / (55.0_f32.to_radians() * 0.5).tan();
    let projection = [
        f / aspect.max(0.01),0.0,0.0,0.0,
        0.0,f,0.0,0.0,
        0.0,0.0,(far+near)/(near-far),-1.0,
        0.0,0.0,(2.0*far*near)/(near-far),0.0
    ];
    let view = [
        1.0,0.0,0.0,0.0, 0.0,1.0,0.0,0.0,
        0.0,0.0,1.0,0.0, 0.0,-2.8,-(25.0 / zoom.clamp(0.45, 3.5)),1.0
    ];
    multiply(projection, multiply(view, model))
}

pub fn resize(width: i32, height: i32) {
    unsafe {
        let w = width.max(1);
        let h = height.max(1);
        ASPECT = w as f32 / h as f32;
        gl::Viewport(0, 0, w, h);
    }
}

pub fn camera_gesture(delta_x: f32, delta_y: f32, zoom_factor: f32) {
    unsafe {
        FRAME += delta_x.clamp(-1.0, 1.0);
        PITCH = (PITCH + delta_y.clamp(-1.0, 1.0)).clamp(-1.15, 1.15);
        if zoom_factor.is_finite() && zoom_factor > 0.0 {
            ZOOM = (ZOOM * zoom_factor).clamp(0.45, 3.5);
        }
    }
}

pub fn reset_camera() {
    unsafe {
        FRAME = 0.55;
        PITCH = -0.18;
        ZOOM = 1.0;
    }
}

pub fn render_frame() {
    unsafe {
        gl::Clear(gl::COLOR_BUFFER_BIT | gl::DEPTH_BUFFER_BIT);
        if !READY { return; }
        let mvp = make_mvp(FRAME, PITCH, ZOOM, ASPECT);
        gl::UseProgram(PROGRAM);
        let location = gl::GetUniformLocation(PROGRAM, b"u_mvp\0".as_ptr() as *const gl::types::GLchar);
        gl::UniformMatrix4fv(location, 1, gl::FALSE, mvp.as_ptr());
        let sampler = gl::GetUniformLocation(PROGRAM, b"u_atlas\0".as_ptr() as *const gl::types::GLchar);
        gl::Uniform1i(sampler, 0);
        gl::ActiveTexture(gl::TEXTURE0);
        gl::BindTexture(gl::TEXTURE_2D, TEXTURE);
        gl::BindBuffer(gl::ARRAY_BUFFER, VBO);
        gl::EnableVertexAttribArray(0);
        gl::EnableVertexAttribArray(1);
        gl::VertexAttribPointer(0, 3, gl::FLOAT, gl::FALSE, 5 * 4, ptr::null());
        gl::VertexAttribPointer(1, 2, gl::FLOAT, gl::FALSE, 5 * 4, (3 * 4) as *const c_void);
        gl::DrawArrays(gl::TRIANGLES, 0, VERTEX_COUNT);
        gl::DisableVertexAttribArray(0);
        gl::DisableVertexAttribArray(1);
    }
}


/// Replace the development atlas with a validated 48x16 RGBA texture atlas.
/// The OpenGL context must be current on the calling thread.
pub fn set_texture_atlas_rgba(pixels: &[u8]) -> bool {
    if pixels.len() != 64 * 16 * 4 { return false; }
    unsafe {
        if !READY || TEXTURE == 0 { return false; }
        gl::BindTexture(gl::TEXTURE_2D, TEXTURE);
        gl::PixelStorei(gl::UNPACK_ALIGNMENT, 1);
        gl::TexImage2D(gl::TEXTURE_2D, 0, gl::RGBA as i32, 64, 16, 0, gl::RGBA, gl::UNSIGNED_BYTE, pixels.as_ptr() as *const c_void);
        gl::BindTexture(gl::TEXTURE_2D, 0);
        true
    }
}