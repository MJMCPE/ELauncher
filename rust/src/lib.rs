use jni::objects::{JByteArray, JObject, JString};
use jni::sys::{jboolean, jint, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

pub mod engine;

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeEngineStatus(
    env: JNIEnv,
    _this: JObject,
) -> jstring {
    let output = env
        .new_string(engine::status())
        .expect("could not allocate Java status string");
    output.into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeInitRenderer(
    _env: JNIEnv,
    _this: JObject,
) -> jboolean {
    if engine::renderer::initialize() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeResizeRenderer(
    _env: JNIEnv,
    _this: JObject,
    width: jint,
    height: jint,
) {
    engine::renderer::resize(width, height);
}

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeRenderFrame(
    _env: JNIEnv,
    _this: JObject,
) {
    engine::renderer::render_frame();
}

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeCameraGesture(
    _env: JNIEnv,
    _this: JObject,
    delta_x: jni::sys::jfloat,
    delta_y: jni::sys::jfloat,
    zoom_factor: jni::sys::jfloat,
) {
    engine::renderer::camera_gesture(delta_x, delta_y, zoom_factor);
}


#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeResetCamera(
    _env: JNIEnv,
    _this: JObject,
) {
    engine::renderer::reset_camera();
}

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeSetTextureAtlas(
    mut env: JNIEnv, _this: JObject, pixels: JByteArray,
) -> jboolean {
    match env.convert_byte_array(pixels) {
        Ok(bytes) if engine::renderer::set_texture_atlas_rgba(&bytes) => JNI_TRUE,
        _ => JNI_FALSE,
    }
}
#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativePingServer(
    mut env: JNIEnv,
    _this: JObject,
    address: JString,
) -> jstring {
    let result = match env.get_string(&address) {
        Ok(value) => {
            let address_text = value.to_string_lossy().into_owned();
            match engine::protocol::status::ping_server(
                &address_text,
                std::time::Duration::from_secs(5),
            ) {
                Ok(json) => format!("OK\n{}", json),
                Err(error) => format!("ERROR\n{}", error),
            }
        }
        Err(_) => "ERROR\nCould not read server address".to_string(),
    };
    env.new_string(result)
        .expect("could not allocate server status string")
        .into_raw()
}
