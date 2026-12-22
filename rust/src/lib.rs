use jni::objects::JClass;
use jni::sys::jstring;
use jni::JNIEnv;

pub mod engine;

#[no_mangle]
pub extern "system" fn Java_com_markjester_eaglercraftlauncher_MainActivity_nativeEngineStatus(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let output = env
        .new_string(engine::status())
        .expect("could not allocate Java status string");
    output.into_raw()
}
