#include <jni.h>
#include <android/log.h>
#include <functional>

#include <lsplant.hpp>
#include "shadowhook.h"

#define LOG_TAG "mgx-native"

extern "C" {

// from art_symbol_resolver.cpp
extern "C" void *mgx_find_art_symbol (const char *name, size_t len);
extern "C" void *mgx_find_art_symbol_prefix (const char *prefix, size_t len);
extern "C" bool mgx_elf_view_init ();
extern "C" bool mgx_get_debugdata (const void **data, size_t *size);
extern "C" bool mgx_set_mini_elf (const void *data, size_t size);

namespace {

bool g_initialized = false;

void *inline_hooker (void *target, void *hooker) {
  void *orig = nullptr;
  void *stub = shadowhook_hook_func_addr(target, hooker, &orig);
  if (!stub) {
    int err = shadowhook_get_errno();
    __android_log_print(ANDROID_LOG_ERROR, LOG_TAG,
      "inline hook failed for %p (hooker %p): #%d %s", target, hooker, err, shadowhook_to_errmsg(err));
  }
  return stub ? orig : nullptr;
}

bool inline_unhooker (void *func) {
  return shadowhook_unhook(func) == 0;
}

} // namespace

JNIEXPORT jboolean JNICALL
Java_moe_kirao_mgx_plugins_MgxNative_nativeInit (JNIEnv *env, jclass) {
  if (g_initialized) {
    return JNI_TRUE;
  }
  if (shadowhook_init(SHADOWHOOK_MODE_UNIQUE, false) != 0) {
    __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "shadowhook init failed");
    return JNI_FALSE;
  }
  __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "shadowhook init ok, calling lsplant::Init");
  {
    const void *debugdata = nullptr;
    size_t debug_size = 0;
    if (mgx_get_debugdata(&debugdata, &debug_size)) {
      __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "gnu_debugdata: %zu bytes", debug_size);
      jbyteArray jcompressed = env->NewByteArray((jsize) debug_size);
      if (jcompressed) {
        env->SetByteArrayRegion(jcompressed, 0, (jsize) debug_size, (const jbyte *) debugdata);
        jclass cls = env->FindClass("moe/kirao/mgx/plugins/MgxNative");
        jobject jresult = env->CallStaticObjectMethod(cls,
          env->GetStaticMethodID(cls, "decompressXz", "([B)[B"), jcompressed);
        if (env->ExceptionCheck()) {
          env->ExceptionDescribe();
          env->ExceptionClear();
          __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "gnu_debugdata decompression failed");
        } else if (jresult) {
          jsize len = env->GetArrayLength((jbyteArray) jresult);
          jbyte *bytes = env->GetByteArrayElements((jbyteArray) jresult, nullptr);
          __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "mini-elf decompressed: %d bytes", len);
          if (!mgx_set_mini_elf(bytes, (size_t) len)) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "failed to parse mini-ELF");
          }
          env->ReleaseByteArrayElements((jbyteArray) jresult, bytes, JNI_ABORT);
        } else {
          __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "decompressXz returned null");
        }
      }
    } else {
      __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "no .gnu_debugdata section (SHT_SYMTAB may be present)");
    }
  }
  lsplant::InitInfo info {
    .inline_hooker = inline_hooker,
    .inline_unhooker = inline_unhooker,
    .art_symbol_resolver = [](std::string_view symbol) -> void * {
      return mgx_find_art_symbol(symbol.data(), symbol.size());
    },
    .art_symbol_prefix_resolver = [](std::string_view prefix) -> void * {
      return mgx_find_art_symbol_prefix(prefix.data(), prefix.size());
    },
  };
  g_initialized = lsplant::Init(env, info);
  __android_log_print(g_initialized ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR, LOG_TAG,
    "lsplant init %s", g_initialized ? "ok" : "failed");
  return g_initialized ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_moe_kirao_mgx_plugins_MgxNative_nativeDeoptimize (JNIEnv *env, jclass, jobject method) {
  if (!g_initialized) {
    return JNI_FALSE;
  }
  return lsplant::Deoptimize(env, method) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jobject JNICALL
Java_moe_kirao_mgx_plugins_MgxHooker_doHook (JNIEnv *env, jobject thiz, jobject original, jobject callback) {
  if (!g_initialized) {
    return nullptr;
  }
  return lsplant::Hook(env, original, thiz, callback);
}

JNIEXPORT jboolean JNICALL
Java_moe_kirao_mgx_plugins_MgxHooker_doUnhook (JNIEnv *env, jobject, jobject original) {
  if (!g_initialized) {
    return JNI_FALSE;
  }
  return lsplant::UnHook(env, original) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
