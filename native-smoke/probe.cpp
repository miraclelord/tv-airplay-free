// SPDX-License-Identifier: GPL-3.0-only
#include <jni.h>
#include <android/log.h>
extern "C" int api19_c_probe(void);
extern "C" JNIEXPORT jint JNICALL
Java_org_tvairplayfree_deviceprobe_NativeSmoke_apiLevel(JNIEnv *, jclass) {
    __android_log_print(ANDROID_LOG_INFO, "Api19Smoke", "Compiled for API %d", __ANDROID_API__);
    return api19_c_probe();
}
