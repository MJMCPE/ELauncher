use std::ffi::{c_char, c_void, CString};
use std::ptr;

#[link(name = "EGL")]
extern "C" {
    fn eglGetProcAddress(procname: *const c_char) -> *const c_void;
}

static mut PROGRAM: u32 = 0;
static mut VBO: u32 = 0;
static mut VERTEX_COUNT: i32 = 0;
static mut READY: bool = false;
static mut FRAME: f32 = 0.0;
static mut ASPECT: f32 = 1.0;

// A small generated voxel terrain preview. Each vertex stores xyz + rgb.
fn push_quad(out: &mut Vec<f32>, points: [[f32; 3]; 4], color: [f32; 3]) {
    let order = [0usize, 1, 2, 0, 2, 3];
    for index in order {
        out.extend_from_slice(&points[index]);
        out.extend_from_slice(&color);
    }
}

fn terrain_height(x: i32, z: i32) -> i32 {
    let wave = ((x as f32 * 0.52).sin() * 1.2
        + (z as f32 * 0.41).cos() * 1.0
        + ((x * 3 + z * 5) % 4) as f32 * 0.22).round() as i32;
    (3 + wave).clamp(1, 5)
}

fn build_terrain() -> Vec<f32> {
    const SIZE: i32 = 16;
    const BLOCK: f32 = 0.8;
    let mut vertices = Vec::new();

    for z in 0..SIZE {
        for x in 0..SIZE {
            let h = terrain_height(x, z);
            let x0 = (x as f32 - SIZE as f32 * 0.5) * BLOCK;
            let x1 = x0 + BLOCK;
            let z0 = (z as f32 - SIZE as f32 * 0.5) * BLOCK;
            let z1 = z0 + BLOCK;
            let y = h as f32 * BLOCK;

            // Grass top face.
            push_quad(&mut vertices, [
                [x0,y,z0], [x0,y,z1], [x1,y,z1], [x1,y,z0]
            ], [0.30, 0.68, 0.27]);

            // Only expose the vertical faces where a neighboring column is lower.
            let neighbors = [
                (x - 1, z, [[x0,0.0,z0],[x0,0.0,z1],[x0,y,z1],[x0,y,z0]], [0.42,0.29,0.17]),
                (x + 1, z, [[x1,0.0,z1],[x1,0.0,z0],[x1,y,z0],[x1,y,z1]], [0.50,0.34,0.20]),
                (x, z - 1, [[x1,0.0,z0],[x0,0.0,z0],[x0,y,z0],[x1,y,z0]], [0.45,0.31,0.18]),
                (x, z + 1, [[x0,0.0,z1],[x1,0.0,z1],[x1,y,z1],[x0,y,z1]], [0.38,0.26,0.15]),
            ];

            for (nx, nz, face, side_color) in neighbors {
                let neighbor = if nx < 0 || nz < 0 || nx >= SIZE || nz >= SIZE {
                    0
                } else {
                    terrain_height(nx, nz)
                };
                if neighbor < h {
                    let lower = neighbor as f32 * BLOCK;
                    let mut visible = face;
                    visible[0][1] = lower;
                    visible[1][1] = lower;
                    // Add a grass rim at the top and dirt/stone below it.
                    let rim = BLOCK.min(y - lower);
                    let rim_bottom = y - rim;
                    let mut upper = visible;
                    upper[0][1] = rim_bottom;
                    upper[1][1] = rim_bottom;
                    push_quad(&mut vertices, upper, side_color);
                    if rim_bottom > lower {
                        let mut lower_face = visible;
                        lower_face[2][1] = rim_bottom;
                        lower_face[3][1] = rim_bottom;
                        push_quad(&mut vertices, lower_face, [0.34,0.25,0.17]);
                    }
                }
            }
        }
    }
    vertices
}

pub fn initialize() -> bool {
    unsafe {
        gl::load_with(|name| {
            let Ok(name) = CString::new(name) else { return ptr::null(); };
            eglGetProcAddress(name.as_ptr())
        });

        let vertex_source = CString::new(
            "#version 300 es\nlayout(location=0) in vec3 position;\nlayout(location=1) in vec3 faceColor;\nuniform mat4 u_mvp;\nout vec3 v_color;\nvoid main(){gl_Position=u_mvp*vec4(position,1.0);v_color=faceColor;}"
        ).unwrap();
        let fragment_source = CString::new(
            "#version 300 es\nprecision mediump float;\nin vec3 v_color;\nout vec4 color;\nvoid main(){color=vec4(v_color,1.0);}"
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
        let count = (terrain.len() / 6) as i32;
        let mut buffer = 0;
        gl::GenBuffers(1, &mut buffer);
        gl::BindBuffer(gl::ARRAY_BUFFER, buffer);
        gl::BufferData(gl::ARRAY_BUFFER,
            (terrain.len() * std::mem::size_of::<f32>()) as isize,
            terrain.as_ptr() as *const c_void, gl::STATIC_DRAW);

        PROGRAM = program;
        VBO = buffer;
        VERTEX_COUNT = count;
        READY = true;
        FRAME = 0.0;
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

fn make_mvp(angle: f32, aspect: f32) -> [f32; 16] {
    let (s, c) = angle.sin_cos();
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
        0.0,0.0,1.0,0.0, 0.0,-2.8,-25.0,1.0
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

pub fn render_frame() {
    unsafe {
        gl::Clear(gl::COLOR_BUFFER_BIT | gl::DEPTH_BUFFER_BIT);
        if !READY { return; }
        FRAME += 0.0025;
        let mvp = make_mvp(FRAME, ASPECT);
        gl::UseProgram(PROGRAM);
        let location = gl::GetUniformLocation(PROGRAM, b"u_mvp\0".as_ptr() as *const gl::types::GLchar);
        gl::UniformMatrix4fv(location, 1, gl::FALSE, mvp.as_ptr());
        gl::BindBuffer(gl::ARRAY_BUFFER, VBO);
        gl::EnableVertexAttribArray(0);
        gl::EnableVertexAttribArray(1);
        gl::VertexAttribPointer(0, 3, gl::FLOAT, gl::FALSE, 6 * 4, ptr::null());
        gl::VertexAttribPointer(1, 3, gl::FLOAT, gl::FALSE, 6 * 4, (3 * 4) as *const c_void);
        gl::DrawArrays(gl::TRIANGLES, 0, VERTEX_COUNT);
        gl::DisableVertexAttribArray(0);
        gl::DisableVertexAttribArray(1);
    }
}
