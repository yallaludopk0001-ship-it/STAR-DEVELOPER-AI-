package com.stardeveloperai.app

/**
 * Reports whether the app-bundled Android/Bionic native component can be loaded.
 * This is a native integration probe, not a shell or a general-purpose Linux runtime.
 */
internal object NativeRuntime {
    private val loadFailure: String?

    init {
        loadFailure = try {
            System.loadLibrary("star_runtime")
            null
        } catch (error: UnsatisfiedLinkError) {
            error.message ?: "Native library could not be loaded"
        } catch (error: SecurityException) {
            error.message ?: "Native library loading was blocked"
        }
    }

    private external fun nativeRuntimeInfo(): String

    fun status(): String {
        val failure = loadFailure
        if (failure != null) {
            return "Native component unavailable: $failure"
        }
        return try {
            nativeRuntimeInfo()
        } catch (error: UnsatisfiedLinkError) {
            "Native component unavailable: JNI entry point could not be resolved"
        }
    }
}
