use std::ffi::{c_char, c_void, CString};
use std::ptr;

#[link(name = "EGL")]
extern "C" {
    fn eglGetProcAddress(procname: *const c_char) -> *const c_void;
}

static mut PROGRAM: u32 = 0;
static mut VBO: u32 = 0;
static mut READY: bool = false;
static mut FRAME: f32 = 0.0;

// Interleaved position (xyz) and face color (rgb) for a six-sided cube.
const VERTICES: [f32; 216] = [
    // Front
    -0.6,-0.6, 0.6, 0.20,0.75,0.48,  0.6,-0.6, 0.6, 0.20,0.75,0.48,  0.6,0.6,0.6, 0.20,0.75,0.48,
    -0.6,-0.6, 0.6, 0.20,0.75,0.48,  0.6,0.6,0.6, 0.20,0.75,0.48, -0.6,0.6,0.6, 0.20,0.75,0.48,
    // Back
    0.6,-0.6,-0.6, 0.12,0.48,0.32, -0.6,-0.6,-0.6, 0.12,0.48,0.32, -0.6,0.6,-0.6, 0.12,0.48,0.32,
    0.6,-0.6,-0.6, 0.12,0.48,0.32, -0.6,0.6,-0.6, 0.12,0.48,0.32, 0.6,0.6,-0.6, 0.12,0.48,0.32,
    // Left
    -0.6,-0.6,-0.6, 0.16,0.58,0.38, -0.6,-0.6,0.6, 0.16,0.58,0.38, -0.6,0.6,0.6, 0.16,0.58,0.38,
    -0.6,-0.6,-0.6, 0.16,0.58,0.38, -0.6,0.6,0.6, 0.16,0.58,0.38, -0.6,0.6,-0.6, 0.16,0.58,0.38,
    // Right
    0.6,-0.6,0.6, 0.26,0.82,0.52, 0.6,-0.6,-0.6, 0.26,0.82,0.52, 0.6,0.6,-0.6, 0.26,0.82,0.52,
    0.6,-0.6,0.6, 0.26,0.82,0.52, 0.6,0.6,-0.6, 0.26,0.82,0.52, 0.6,0.6,0.6, 0.26,0.82,0.52,
    // Top
    -0.6,0.6,0.6, 0.38,0.88,0.58, 0.6,0.6,0.6, 0.38,0.88,0.58, 0.6,0.6,-0.6, 0.38,0.88,0.58,
    -0.6,0.6,0.6, 0.38,0.88,0.58, 0.6,0.6,-0.6, 0.38,0.88,0.58, -0.6,0.6,-0.6, 0.38,0.88,0.58,
    // Bottom
    -0.6,-0.6,-0.6, 0.10,0.38,0.25, 0.6,-0.6,-0.6, 0.10,0.38,0.25, 0.6,-0.6,0.6, 0.10,0.38,0.25,
    -0.6,-0.6,-0.6, 0.10,0.38,0.25, 0.6,-0.6,0.6, 0.10,0.38,0.25, -0.6,-0.6,0.6, 0.10,0.38,0.25,
];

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

        let mut buffer = 0;
        gl::GenBuffers(1, &mut buffer);
        gl::BindBuffer(gl::ARRAY_BUFFER, buffer);
        gl::BufferData(gl::ARRAY_BUFFER, (VERTICES.len() * std::mem::size_of::<f32>()) as isize,
            VERTICES.as_ptr() as *const c_void, gl::STATIC_DRAW);

        PROGRAM = program;
        VBO = buffer;
        READY = true;
        FRAME = 0.0;
        gl::Enable(gl::DEPTH_TEST);
        gl::DepthFunc(gl::LEQUAL);
        gl::ClearColor(0.035, 0.055, 0.08, 1.0);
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
                a[0 * 4 + row] * b[col * 4 + 0] +
                a[1 * 4 + row] * b[col * 4 + 1] +
                a[2 * 4 + row] * b[col * 4 + 2] +
                a[3 * 4 + row] * b[col * 4 + 3];
        }
    }
    out
}

fn make_mvp(angle: f32, aspect: f32) -> [f32; 16] {
    let (s, c) = angle.sin_cos();
    let (sy, cy) = (angle * 0.72).sin_cos();
    let rotation_y = [
        cy,0.0,-sy,0.0, 0.0,1.0,0.0,0.0, sy,0.0,cy,0.0, 0.0,0.0,0.0,1.0
    ];
    let rotation_x = [
        1.0,0.0,0.0,0.0, 0.0,c,s,0.0, 0.0,-s,c,0.0, 0.0,0.0,0.0,1.0
    ];
    let model = multiply(rotation_y, rotation_x);
    let near = 0.1;
    let far = 20.0;
    let f = 1.0 / (45.0_f32.to_radians() * 0.5).tan();
    let projection = [
        f / aspect.max(0.01),0.0,0.0,0.0,
        0.0,f,0.0,0.0,
        0.0,0.0,(far+near)/(near-far),-1.0,
        0.0,0.0,(2.0*far*near)/(near-far),0.0
    ];
    let view = [
        1.0,0.0,0.0,0.0, 0.0,1.0,0.0,0.0,
        0.0,0.0,1.0,0.0, 0.0,0.0,-3.2,1.0
    ];
    multiply(projection, multiply(view, model))
}

static mut ASPECT: f32 = 1.0;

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
        FRAME += 0.012;
        let mvp = make_mvp(FRAME, ASPECT);
        gl::UseProgram(PROGRAM);
        let location = gl::GetUniformLocation(PROGRAM, b"u_mvp\0".as_ptr() as *const gl::types::GLchar);
        gl::UniformMatrix4fv(location, 1, gl::FALSE, mvp.as_ptr());
        gl::BindBuffer(gl::ARRAY_BUFFER, VBO);
        gl::EnableVertexAttribArray(0);
        gl::EnableVertexAttribArray(1);
        gl::VertexAttribPointer(0, 3, gl::FLOAT, gl::FALSE, 6 * 4, ptr::null());
        gl::VertexAttribPointer(1, 3, gl::FLOAT, gl::FALSE, 6 * 4, (3 * 4) as *const c_void);
        gl::DrawArrays(gl::TRIANGLES, 0, 36);
        gl::DisableVertexAttribArray(0);
        gl::DisableVertexAttribArray(1);
    }
}
