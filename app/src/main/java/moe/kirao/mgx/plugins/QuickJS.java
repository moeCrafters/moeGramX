package moe.kirao.mgx.plugins;

import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

public final class QuickJS {
  private static final AtomicBoolean LOADED = new AtomicBoolean(false);
  private static volatile Throwable loadError;

  public static boolean isAvailable () {
    tryLoad();
    return loadError == null;
  }

  private static void tryLoad () {
    if (LOADED.compareAndSet(false, true)) {
      try {
        System.loadLibrary("qjsplugin");
      } catch (Throwable t) {
        loadError = t;
        Log.e("QuickJS", "libqjsplugin unavailable", t);
      }
    }
  }

  public static final int DISPATCH_EVENT = 0;
  public static final int DISPATCH_RESOLVE = 1;
  public static final int DISPATCH_DESTROY = 2;

  private QuickJS () { }

  public static long createRuntime () throws Throwable {
    tryLoad();
    if (loadError != null) {
      throw loadError;
    }
    return nativeCreateRuntime();
  }

  public static String eval (long runtime, String code) {
    String result = nativeEval(runtime, code);
    if (result != null && result.startsWith("\u0001ERR\u0001")) {
      String message = result.substring(5);
      Log.e("QuickJS", "eval failed: " + message);
      throw new RuntimeException("JS error: " + message);
    }
    return result;
  }

  public static void dispatch (long runtime, int type, String arg1, String arg2, String arg3) {
    nativeDispatch(runtime, type, arg1, arg2, arg3);
  }

  public static String dispatchSync (long runtime, String funcName, String payloadJson, int timeoutMs) {
    return nativeDispatchSync(runtime, funcName, payloadJson, timeoutMs);
  }

  public static void destroy (long runtime) {
    nativeDispatch(runtime, DISPATCH_DESTROY, null, null, null);
    nativeDestroyRuntime(runtime);
  }

  static String jniBridge (long runtime, String kind, String payloadJson) {
    return PluginManager.jniBridge(runtime, kind, payloadJson);
  }

  private static native long nativeCreateRuntime ();
  private static native void nativeDestroyRuntime (long runtime);
  private static native String nativeEval (long runtime, String code);
  private static native void nativeDispatch (long runtime, int type, String arg1, String arg2, String arg3);
  private static native String nativeDispatchSync (long runtime, String funcName, String payloadJson, int timeoutMs);
}
