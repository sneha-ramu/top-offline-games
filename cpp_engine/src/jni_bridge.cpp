#ifdef __ANDROID__
#include <jni.h>
#include "topgames_c_api.h"

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_topgames_core_AndroidNativePhysicsBridge_nativeCreateWorld(
    JNIEnv*, jobject, jfloat minX, jfloat maxX, jfloat minY, jfloat maxY, jfloat aspectXy
) {
    return reinterpret_cast<jlong>(tg_physics_create(minX, maxX, minY, maxY, aspectXy));
}

JNIEXPORT void JNICALL
Java_com_topgames_core_AndroidNativePhysicsBridge_nativeDestroyWorld(
    JNIEnv*, jobject, jlong handle
) {
    tg_physics_destroy(reinterpret_cast<TgPhysicsWorld*>(handle));
}

JNIEXPORT jint JNICALL
Java_com_topgames_core_AndroidNativePhysicsBridge_nativeAddBody(
    JNIEnv*, jobject, jlong handle, jint id, jfloat x, jfloat y, jfloat radius, jfloat mass
) {
    return tg_physics_add_body(reinterpret_cast<TgPhysicsWorld*>(handle), id, x, y, radius, mass);
}

JNIEXPORT void JNICALL
Java_com_topgames_core_AndroidNativePhysicsBridge_nativeApplyImpulse(
    JNIEnv*, jobject, jlong handle, jint id, jfloat ivx, jfloat ivy, jfloat spin
) {
    tg_physics_apply_impulse(reinterpret_cast<TgPhysicsWorld*>(handle), id, ivx, ivy, spin);
}

JNIEXPORT jintArray JNICALL
Java_com_topgames_core_AndroidNativePhysicsBridge_nativeStep120Hz(
    JNIEnv* env, jobject, jlong handle, jint substeps
) {
    TgStepEvents ev = tg_physics_step_120hz(reinterpret_cast<TgPhysicsWorld*>(handle), substeps);
    jint out[4] = {
        ev.ball_collisions,
        ev.cushion_bounces,
        ev.pockets_sunk,
        static_cast<jint>(ev.max_impact_speed * 10000.0f)
    };
    jintArray arr = env->NewIntArray(4);
    if (arr) env->SetIntArrayRegion(arr, 0, 4, out);
    return arr;
}

} // extern "C"
#endif
