package com.topgames.core

/**
 * Android JNI wrapper for `libtopgames_native.so` (C++17 120Hz physics & audio mixer).
 * Automatically loads the native library when compiled with Android NDK, and falls back
 * gracefully to `NativePhysicsWorld2D` when built without NDK.
 */
object AndroidNativePhysicsBridge {
    val isNativeLoaded: Boolean = runCatching {
        System.loadLibrary("topgames_native")
        true
    }.getOrDefault(false)

    external fun nativeCreateWorld(minX: Float, maxX: Float, minY: Float, maxY: Float, aspectXy: Float): Long
    external fun nativeDestroyWorld(handle: Long)
    external fun nativeAddBody(handle: Long, id: Int, x: Float, y: Float, radius: Float, mass: Float): Int
    external fun nativeApplyImpulse(handle: Long, id: Int, ivx: Float, ivy: Float, spin: Float)
    external fun nativeStep120Hz(handle: Long, substeps: Int): IntArray
}
