use std::ffi::{c_char, c_void, CString};
use std::ptr;

#[link(name = "EGL")]
extern "C" {
    fn eglGetProcAddress(procname: *const c_char) -> *const c_void;
}

static mut PROGRAM: u32 = 0;
static mut VBO: u32 = 0;
static mut READY: bool = false;

const VERTICES: [f32; 9] = [
    0.0, 0.65, 0.0,
    -0.65, -0.5, 0.0,
    0.65, -0.5, 0.0,
];

pub fn initialize() -> bool {
    unsafe {
        gl::load_with(|name| {
            let Ok(name) = CString::new(name) else {
                return ptr::null();
            };
            eglGetProcAddress(name.as_ptr())
        });

        let vertex_source = CString::new(
            "#version 300 es\nlayout(location=0) in vec3 position;\nvoid main(){gl_Position=vec4(position,1.0);}"
        ).unwrap();
        let fragment_source = CString::new(
            "#version 300 es\nprecision mediump float;\nout vec4 color;\nvoid main(){color=vec4(0.20,0.75,0.48,1.0);}"
        ).unwrap();

        let vertex = compile_shader(gl::VERTEX_SHADER, &vertex_source);
        let fragment = compile_shader(gl::FRAGMENT_SHADER, &fragment_source);
        if vertex == 0 || fragment == 0 {
            READY = false;
            return false;
        }

        let program = gl::CreateProgram();
        gl::AttachShader(program, vertex);
        gl::AttachShader(program, fragment);
        gl::LinkProgram(program);
        gl::DeleteShader(vertex);
        gl::DeleteShader(fragment);

        let mut linked = 0;
        gl::GetProgramiv(program, gl::LINK_STATUS, &mut linked);
        if linked == 0 {
            gl::DeleteProgram(program);
            READY = false;
            return false;
        }

        let mut buffer = 0;
        gl::GenBuffers(1, &mut buffer);
        gl::BindBuffer(gl::ARRAY_BUFFER, buffer);
        gl::BufferData(
            gl::ARRAY_BUFFER,
            (VERTICES.len() * std::mem::size_of::<f32>()) as isize,
            VERTICES.as_ptr() as *const c_void,
            gl::STATIC_DRAW,
        );

        PROGRAM = program;
        VBO = buffer;
        READY = true;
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
    if compiled == 0 {
        gl::DeleteShader(shader);
        return 0;
    }
    shader
}

pub fn resize(width: i32, height: i32) {
    unsafe {
        gl::Viewport(0, 0, width.max(0), height.max(0));
    }
}

pub fn render_frame() {
    unsafe {
        gl::Clear(gl::COLOR_BUFFER_BIT | gl::DEPTH_BUFFER_BIT);
        if !READY {
            return;
        }

        gl::UseProgram(PROGRAM);
        gl::BindBuffer(gl::ARRAY_BUFFER, VBO);
        gl::EnableVertexAttribArray(0);
        gl::VertexAttribPointer(
            0,
            3,
            gl::FLOAT,
            gl::FALSE,
            0,
            ptr::null(),
        );
        gl::DrawArrays(gl::TRIANGLES, 0, 3);
        gl::DisableVertexAttribArray(0);
    }
}
