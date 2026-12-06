#include <jni.h>
#include <pthread.h>
#include <semaphore.h>
#include <time.h>
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <android/log.h>
#include <atomic>
#include <mutex>
#include <deque>
#include <string>
#include <unordered_set>

#include "quickjs/quickjs.h"

extern "C" {

static JavaVM *jvm = nullptr;
static jclass jQuickJSClass = nullptr;
static jmethodID jniBridgeMethod = nullptr;

#define ERR_PREFIX "\x01ERR\x01"

jint JNI_OnLoad (JavaVM *vm, void *) {
  jvm = vm;
  JNIEnv *env;
  if (vm->GetEnv((void **) &env, JNI_VERSION_1_6) != JNI_OK) {
    return JNI_ERR;
  }
  jclass cls = env->FindClass("moe/kirao/mgx/plugins/QuickJS");
  if (!cls) {
    return JNI_ERR;
  }
  jQuickJSClass = (jclass) env->NewGlobalRef(cls);
  jniBridgeMethod = env->GetStaticMethodID(cls, "jniBridge", "(JLjava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
  if (!jniBridgeMethod) {
    return JNI_ERR;
  }
  return JNI_VERSION_1_6;
}

enum TaskType { TASK_EVAL, TASK_EVENT, TASK_RESOLVE, TASK_HOOKSYNC, TASK_DESTROY };

struct Task {
  TaskType type;
  char *arg1;
  char *arg2;
  char *arg3;
  sem_t *done;
  sem_t doneStorage;
  char *result;
  std::atomic<int> *owners;
};

static void freeTask (Task *task) {
  sem_destroy(&task->doneStorage);
  free(task->arg1);
  free(task->arg2);
  free(task->arg3);
  free(task->result);
  delete task->owners;
  delete task;
}

struct Runtime {
  JSRuntime *rt;
  JSContext *ctx;
  pthread_t thread;
  std::mutex mutex;
  std::deque<Task *> queue;
  std::atomic<bool> running;
  sem_t wake;
  std::atomic<int> refs;
};

static Runtime *runtimeOf (JSContext *ctx) {
  return (Runtime *) JS_GetContextOpaque(ctx);
}

static char *xstrdup_jni (JNIEnv *env, jstring str) {
  if (!str) {
    return nullptr;
  }
  const char *utf = env->GetStringUTFChars(str, nullptr);
  char *copy = utf ? strdup(utf) : nullptr;
  if (utf) {
    env->ReleaseStringUTFChars(str, utf);
  }
  return copy;
}

static char *jsToStringDup (JSContext *ctx, JSValue value, bool *ok) {
  size_t len;
  const char *str = JS_ToCStringLen(ctx, &len, value);
  if (!str) {
    *ok = false;
    return nullptr;
  }
  *ok = true;
  char *copy = strdup(str);
  JS_FreeCString(ctx, str);
  return copy;
}

static JSValue jsBridge (JSContext *ctx, JSValueConst, int argc, JSValueConst *argv) {
  Runtime *rt = runtimeOf(ctx);
  if (!rt || argc < 1) {
    return JS_ThrowInternalError(ctx, "bridge unavailable");
  }
  bool okKind = false, okPayload = false;
  char *kind = jsToStringDup(ctx, argv[0], &okKind);
  char *payload = argc > 1 && !JS_IsUndefined(argv[1]) && !JS_IsNull(argv[1])
    ? jsToStringDup(ctx, argv[1], &okPayload) : nullptr;

  JSValue result;
  if (okKind) {
    JNIEnv *env;
    bool attached = false;
    if (jvm->GetEnv((void **) &env, JNI_VERSION_1_6) != JNI_OK) {
      jvm->AttachCurrentThread(&env, nullptr);
      attached = true;
    }
    jstring jKind = kind ? env->NewStringUTF(kind) : nullptr;
    jstring jPayload = payload ? env->NewStringUTF(payload) : nullptr;
    auto resultString = (jstring) env->CallStaticObjectMethod(jQuickJSClass, jniBridgeMethod,
      (jlong) (intptr_t) rt, jKind, jPayload);
    char *response = xstrdup_jni(env, resultString);
    if (resultString) {
      env->DeleteLocalRef(resultString);
    }
    if (jKind) {
      env->DeleteLocalRef(jKind);
    }
    if (jPayload) {
      env->DeleteLocalRef(jPayload);
    }
    if (attached) {
      jvm->DetachCurrentThread();
    }

    if (response) {
      JSValue parsedJson = JS_ParseJSON(ctx, response, strlen(response), "<bridge>");
      if (JS_IsException(parsedJson)) {
        JS_FreeValue(ctx, parsedJson);
        parsedJson = JS_ParseJSON(ctx, "{}", 2, "<bridge>");
      }
      free(response);
      result = parsedJson;
    } else {
      result = JS_UNDEFINED;
    }
  } else {
    result = JS_ThrowTypeError(ctx, "bridge: invalid kind");
  }
  free(kind);
  free(payload);
  return result;
}

static char *exceptionToString (JSContext *ctx) {
  JSValue exception = JS_GetException(ctx);
  bool ok = false;
  char *message = jsToStringDup(ctx, exception, &ok);
  JSValue stack = JS_GetPropertyStr(ctx, exception, "stack");
  char *stackStr = jsToStringDup(ctx, stack, &ok);
  JS_FreeValue(ctx, stack);
  JS_FreeValue(ctx, exception);
  size_t mlen = message ? strlen(message) : 0;
  size_t slen = stackStr ? strlen(stackStr) : 0;
  char *out = (char *) malloc(mlen + slen + 2);
  if (out) {
    if (message) {
      memcpy(out, message, mlen);
    }
    if (slen > 0) {
      out[mlen] = '\n';
      memcpy(out + mlen + 1, stackStr, slen);
      out[mlen + 1 + slen] = '\0';
    } else {
      out[mlen] = '\0';
    }
  }
  free(message);
  free(stackStr);
  return out;
}

static void reportError (JSContext *ctx) {
  char *text = exceptionToString(ctx);
  __android_log_print(ANDROID_LOG_ERROR, "qjsplugin", "JS error: %s", text ? text : "(unknown)");
  free(text);
}

static void runTask (Runtime *rt, Task *task) {
  switch (task->type) {
    case TASK_EVAL: {
      JSValue result = JS_Eval(rt->ctx, task->arg1, strlen(task->arg1), "<plugin>", JS_EVAL_TYPE_GLOBAL);
      if (JS_IsException(result)) {
        char *text = exceptionToString(rt->ctx);
        __android_log_print(ANDROID_LOG_ERROR, "qjsplugin", "Plugin eval error: %s", text ? text : "(unknown)");
        if (task->done) {
          task->result = text ? strdup((std::string(ERR_PREFIX) + text).c_str()) : strdup(ERR_PREFIX "exception");
        }
        free(text);
      } else if (task->done) {
        bool ok = false;
        if (JS_IsUndefined(result)) {
          ok = true;
          task->result = strdup("undefined");
        } else {
          task->result = jsToStringDup(rt->ctx, result, &ok);
        }
        if (!(ok && task->result)) {
          task->result = strdup(ERR_PREFIX "exception");
        }
      }
      JS_FreeValue(rt->ctx, result);
      JSContext *ctx1;
      int err;
      while ((err = JS_ExecutePendingJob(rt->rt, &ctx1)) > 0) { }
      if (err < 0) {
        reportError(rt->ctx);
      }
      break;
    }
    case TASK_EVENT: {
      JSValue global = JS_GetGlobalObject(rt->ctx);
      JSValue fn = JS_GetPropertyStr(rt->ctx, global, "__dispatchEvent");
      if (JS_IsFunction(rt->ctx, fn)) {
        JSValueConst args[2];
        args[0] = JS_NewString(rt->ctx, task->arg1);
        args[1] = task->arg2 ? JS_NewString(rt->ctx, task->arg2) : JS_UNDEFINED;
        JSValue result = JS_Call(rt->ctx, fn, JS_UNDEFINED, 2, args);
        if (JS_IsException(result)) {
          reportError(rt->ctx);
        }
        JS_FreeValue(rt->ctx, result);
        JS_FreeValue(rt->ctx, args[0]);
        JS_FreeValue(rt->ctx, args[1]);
      }
      JS_FreeValue(rt->ctx, fn);
      JS_FreeValue(rt->ctx, global);
      JSContext *ctx1;
      int err;
      while ((err = JS_ExecutePendingJob(rt->rt, &ctx1)) > 0) { }
      if (err < 0) {
        reportError(rt->ctx);
      }
      break;
    }
    case TASK_RESOLVE: {
      JSValue global = JS_GetGlobalObject(rt->ctx);
      JSValue fn = JS_GetPropertyStr(rt->ctx, global, "__resolve");
      if (JS_IsFunction(rt->ctx, fn)) {
        JSValueConst args[3];
        args[0] = JS_NewString(rt->ctx, task->arg1);
        args[1] = task->arg2 ? JS_NewString(rt->ctx, task->arg2) : JS_UNDEFINED;
        args[2] = task->arg3 ? JS_TRUE : JS_FALSE;
        JSValue result = JS_Call(rt->ctx, fn, JS_UNDEFINED, 3, args);
        if (JS_IsException(result)) {
          reportError(rt->ctx);
        }
        JS_FreeValue(rt->ctx, result);
        JS_FreeValue(rt->ctx, args[0]);
        JS_FreeValue(rt->ctx, args[1]);
      }
      JS_FreeValue(rt->ctx, fn);
      JS_FreeValue(rt->ctx, global);
      JSContext *ctx1;
      int err;
      while ((err = JS_ExecutePendingJob(rt->rt, &ctx1)) > 0) { }
      if (err < 0) {
        reportError(rt->ctx);
      }
      break;
    }
    case TASK_HOOKSYNC: {
      JSValue global = JS_GetGlobalObject(rt->ctx);
      JSValue fn = JS_GetPropertyStr(rt->ctx, global, task->arg1);
      if (JS_IsFunction(rt->ctx, fn)) {
        JSValueConst args[1];
        args[0] = task->arg2 ? JS_NewString(rt->ctx, task->arg2) : JS_UNDEFINED;
        JSValue result = JS_Call(rt->ctx, fn, JS_UNDEFINED, 1, args);
        if (JS_IsException(result)) {
          reportError(rt->ctx);
          task->result = strdup(ERR_PREFIX "exception");
        } else {
          JSValue s = JS_IsString(result)
            ? JS_DupValue(rt->ctx, result)
            : JS_JSONStringify(rt->ctx, result, JS_UNDEFINED, JS_UNDEFINED);
          if (JS_IsException(s)) {
            JS_FreeValue(rt->ctx, s);
            reportError(rt->ctx);
            task->result = strdup(ERR_PREFIX "exception");
          } else {
            bool ok = false;
            task->result = JS_IsUndefined(s) ? strdup("null") : jsToStringDup(rt->ctx, s, &ok);
            if (!(ok && task->result)) {
              task->result = strdup(ERR_PREFIX "exception");
            }
            JS_FreeValue(rt->ctx, s);
          }
        }
        JS_FreeValue(rt->ctx, result);
        JS_FreeValue(rt->ctx, fn);
        JS_FreeValue(rt->ctx, global);
      } else {
        JS_FreeValue(rt->ctx, fn);
        JS_FreeValue(rt->ctx, global);
        task->result = strdup(ERR_PREFIX "no function");
      }
      break;
    }
    case TASK_DESTROY:
      break;
  }
}

static void *runtimeThread (void *arg) {
  Runtime *rt = (Runtime *) arg;
  rt->rt = JS_NewRuntime();
  if (rt->rt) {
    rt->ctx = JS_NewContext(rt->rt);
    JS_SetContextOpaque(rt->ctx, rt);
    JS_SetMemoryLimit(rt->rt, 64LL * 1024 * 1024);
    JS_SetMaxStackSize(rt->rt, 512 * 1024);
    JS_SetGCThreshold(rt->rt, 16LL * 1024 * 1024);
    JSValue global = JS_GetGlobalObject(rt->ctx);
    JSValue bridgeFn = JS_NewCFunction(rt->ctx, jsBridge, "__bridge", 2);
    JS_SetPropertyStr(rt->ctx, global, "__bridge", bridgeFn);
    JS_FreeValue(rt->ctx, global);
  }

  bool destroyRequested = false;
  int idleSpins = 0;
  while (!destroyRequested) {
    Task *task = nullptr;
    {
      std::lock_guard<std::mutex> lock(rt->mutex);
      if (rt->queue.empty()) {
        if (rt->running.load() == false) {
          break;
        }
      } else {
        task = rt->queue.front();
        rt->queue.pop_front();
      }
    }
    if (task) {
      if (task->type == TASK_DESTROY) {
        destroyRequested = true;
      } else {
        runTask(rt, task);
      }
      if (task->type == TASK_HOOKSYNC) {
        bool last = task->owners->fetch_sub(1) == 1;
        if (task->done) {
          sem_post(task->done);
        }
        if (last) {
          freeTask(task);
        }
      } else {
        if (task->done) {
          sem_post(task->done);
        }
        if (task->type != TASK_EVAL) {
          free(task->arg1);
          free(task->arg2);
          free(task->arg3);
          delete task;
        }
      }
    } else {
      idleSpins++;
      struct timespec ts;
      clock_gettime(CLOCK_REALTIME, &ts);
      ts.tv_sec += 2;
      if (sem_timedwait(&rt->wake, &ts) == 0) {
        idleSpins = 0;
      }
      if (idleSpins >= 3) {
        idleSpins = 0;
        if (rt->rt) {
          JS_RunGC(rt->rt);
        }
      }
    }
  }
  while (true) {
    Task *task = nullptr;
    {
      std::lock_guard<std::mutex> lock(rt->mutex);
      if (rt->queue.empty()) {
        break;
      }
      task = rt->queue.front();
      rt->queue.pop_front();
    }
    if (task->type == TASK_HOOKSYNC) {
      bool last = task->owners->fetch_sub(1) == 1;
      if (task->done) {
        sem_post(task->done);
      }
      if (last) {
        freeTask(task);
      }
    } else {
      if (task->done) {
        sem_post(task->done);
      }
      if (task->type != TASK_EVAL) {
        free(task->arg1);
        free(task->arg2);
        free(task->arg3);
        delete task;
      }
    }
  }

  if (rt->ctx) {
    JS_FreeContext(rt->ctx);
  }
  if (rt->rt) {
    JS_RunGC(rt->rt);
    JS_FreeRuntime(rt->rt);
  }
  rt->running.store(false);
  return nullptr;
}

static Runtime *runtimeFromHandle (jlong handle) {
  return (Runtime *) (intptr_t) handle;
}

static std::mutex g_liveMutex;
static std::unordered_set<Runtime *> g_liveRuntimes;

static Runtime *acquireRuntime (jlong handle) {
  Runtime *rt = runtimeFromHandle(handle);
  if (!rt) {
    return nullptr;
  }
  std::lock_guard<std::mutex> lock(g_liveMutex);
  if (g_liveRuntimes.find(rt) == g_liveRuntimes.end()) {
    return nullptr;
  }
  rt->refs.fetch_add(1, std::memory_order_acquire);
  return rt;
}

static void releaseRuntime (Runtime *rt) {
  if (rt->refs.fetch_sub(1, std::memory_order_acq_rel) == 1) {
    delete rt;
  }
}

JNIEXPORT jlong JNICALL
Java_moe_kirao_mgx_plugins_QuickJS_nativeCreateRuntime (JNIEnv *, jclass) {
  Runtime *rt = new Runtime();
  rt->rt = nullptr;
  rt->ctx = nullptr;
  rt->running.store(true);
  rt->refs.store(1);
  if (sem_init(&rt->wake, 0, 0) != 0) {
    delete rt;
    return 0;
  }
  if (pthread_create(&rt->thread, nullptr, runtimeThread, rt) != 0) {
    delete rt;
    return 0;
  }
  while (rt->running.load() && rt->ctx == nullptr) {
    struct timespec ts = {0, 1 * 1000 * 1000};
    nanosleep(&ts, nullptr);
  }
  if (!rt->ctx) {
    pthread_join(rt->thread, nullptr);
    delete rt;
    return 0;
  }
  {
    std::lock_guard<std::mutex> lock(g_liveMutex);
    g_liveRuntimes.insert(rt);
  }
  return (jlong) (intptr_t) rt;
}

JNIEXPORT void JNICALL
Java_moe_kirao_mgx_plugins_QuickJS_nativeDestroyRuntime (JNIEnv *, jclass, jlong handle) {
  Runtime *rt = runtimeFromHandle(handle);
  if (!rt) {
    return;
  }
  {
    std::lock_guard<std::mutex> lock(g_liveMutex);
    g_liveRuntimes.erase(rt);
  }
  pthread_join(rt->thread, nullptr);
  sem_destroy(&rt->wake);
  releaseRuntime(rt);
}

static void enqueue (JNIEnv *env, Runtime *rt, Task *task, sem_t *done) {
  {
    std::lock_guard<std::mutex> lock(rt->mutex);
    rt->queue.push_back(task);
  }
  sem_post(&rt->wake);
  if (done) {
    while (sem_wait(done) == -1 && errno == EINTR) { }
  }
}

JNIEXPORT jstring JNICALL
Java_moe_kirao_mgx_plugins_QuickJS_nativeEval (JNIEnv *env, jclass, jlong handle, jstring code) {
  Runtime *rt = acquireRuntime(handle);
  if (!rt || !rt->ctx) {
    if (rt) {
      releaseRuntime(rt);
    }
    return env->NewStringUTF(ERR_PREFIX "no runtime");
  }
  char *codeStr = xstrdup_jni(env, code);
  if (!codeStr) {
    releaseRuntime(rt);
    return env->NewStringUTF(ERR_PREFIX "no code");
  }
  Task task;
  memset(&task, 0, sizeof(task));
  task.type = TASK_EVAL;
  task.arg1 = codeStr;
  sem_t done;
  sem_init(&done, 0, 0);
  task.done = &done;
  enqueue(env, rt, &task, &done);
  if (task.result && strncmp(task.result, ERR_PREFIX, sizeof(ERR_PREFIX) - 1) == 0) {
    env->ThrowNew(env->FindClass("java/lang/RuntimeException"), task.result + (sizeof(ERR_PREFIX) - 1));
    jstring result = env->NewStringUTF(ERR_PREFIX "exception");
    free(task.result);
    free(task.arg1);
    sem_destroy(&done);
    releaseRuntime(rt);
    return result;
  }
  jstring result = task.result ? env->NewStringUTF(task.result) : env->NewStringUTF(ERR_PREFIX "eval failed");
  free(task.result);
  free(task.arg1);
  sem_destroy(&done);
  releaseRuntime(rt);
  return result;
}

JNIEXPORT jstring JNICALL
Java_moe_kirao_mgx_plugins_QuickJS_nativeDispatchSync (JNIEnv *env, jclass, jlong handle, jstring funcName, jstring payloadJson, jint timeoutMs) {
  Runtime *rt = acquireRuntime(handle);
  if (!rt || !rt->ctx) {
    if (rt) {
      releaseRuntime(rt);
    }
    return nullptr;
  }
  if (pthread_equal(rt->thread, pthread_self())) {
    releaseRuntime(rt);
    return env->NewStringUTF("\x01REENTRANT\x01");
  }
  Task *task = new Task();
  memset(task, 0, sizeof(Task));
  task->type = TASK_HOOKSYNC;
  task->arg1 = xstrdup_jni(env, funcName);
  task->arg2 = xstrdup_jni(env, payloadJson);
  std::atomic<int> *owners = new std::atomic<int>(2);
  task->owners = owners;
  sem_init(&task->doneStorage, 0, 0);
  task->done = &task->doneStorage;
  {
    std::lock_guard<std::mutex> lock(rt->mutex);
    rt->queue.push_back(task);
  }
  sem_post(&rt->wake);
  struct timespec deadline;
  clock_gettime(CLOCK_REALTIME, &deadline);
  deadline.tv_sec += timeoutMs / 1000;
  deadline.tv_nsec += (long) (timeoutMs % 1000) * 1000L * 1000L;
  if (deadline.tv_nsec >= 1000000000L) {
    deadline.tv_sec++;
    deadline.tv_nsec -= 1000000000L;
  }
  bool got = false;
  int r;
  while ((r = sem_timedwait(&task->doneStorage, &deadline)) == -1 && errno == EINTR) { }
  got = r == 0 || sem_trywait(&task->doneStorage) == 0;
  jstring out = nullptr;
  if (got && task->result != nullptr) {
    out = env->NewStringUTF(task->result);
  }
  if (owners->fetch_sub(1) == 1) {
    freeTask(task);
  }
  releaseRuntime(rt);
  return out;
}

JNIEXPORT void JNICALL
Java_moe_kirao_mgx_plugins_QuickJS_nativeDispatch (JNIEnv *env, jclass, jlong handle, jint type, jstring arg1, jstring arg2, jstring arg3) {
  Runtime *rt = acquireRuntime(handle);
  if (!rt) {
    return;
  }
  if (!rt->ctx) {
    releaseRuntime(rt);
    return;
  }
  if (type == 2 /* DISPATCH_DESTROY */) {
    Task *task = new Task();
    memset(task, 0, sizeof(Task));
    task->type = TASK_DESTROY;
    {
      std::lock_guard<std::mutex> lock(rt->mutex);
      rt->queue.push_back(task);
      rt->running.store(false);
    }
    sem_post(&rt->wake);
    releaseRuntime(rt);
    return;
  }
  Task *task = new Task();
  memset(task, 0, sizeof(Task));
  task->type = type == 0 ? TASK_EVENT : TASK_RESOLVE;
  task->arg1 = xstrdup_jni(env, arg1);
  task->arg2 = xstrdup_jni(env, arg2);
  task->arg3 = xstrdup_jni(env, arg3);
  {
    std::lock_guard<std::mutex> lock(rt->mutex);
    rt->queue.push_back(task);
  }
  sem_post(&rt->wake);
  releaseRuntime(rt);
}

} // extern "C"
