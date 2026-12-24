use jni::{
    EnvUnowned,
    errors::ThrowRuntimeExAndDefault,
    objects::{JClass, JObject},
};

/// Lets the core ask Android which certificates it trusts. `ephyra.shared.core.Certificates` calls it once at launch.
///
/// Not a UniFFI function, since UniFFI cannot pass an Android `Context`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_ephyra_shared_core_Certificates_useAndroid<'caller>(
    mut env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    context: JObject<'caller>,
) {
    env.with_env(|env| rustls_platform_verifier::android::init_with_env(env, context))
        .resolve::<ThrowRuntimeExAndDefault>()
}
