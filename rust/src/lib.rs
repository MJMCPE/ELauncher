use jni::objects::{JClass, JObject};
use jni::sys::{jboolean, jint, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

pub mod engine;

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeEngineStatus(
    mut env: JNIEnv,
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
