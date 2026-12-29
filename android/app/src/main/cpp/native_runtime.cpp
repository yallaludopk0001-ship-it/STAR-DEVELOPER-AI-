#include <jni.h>

#if defined(__aarch64__)
#define STAR_ARCH "ARM64"
#elif defined(__arm__)
#define STAR_ARCH "ARM32"
#elif defined(__x86_64__)
#define STAR_ARCH "x86_64"
#elif defined(__i386__)
#define STAR_ARCH "x86"
#else
#define STAR_ARCH "unknown"
#endif

extern "C" JNIEXPORT jstring JNICALL
Java_com_stardeveloperai_app_NativeRuntime_nativeRuntimeInfo(JNIEnv* env, jobject /* thiz */) {
    const char* message = "Native library loaded: " STAR_ARCH " Android/Bionic component. "
                          "This is not a Linux shell or a complete development toolchain.";
    return env->NewStringUTF(message);
}
