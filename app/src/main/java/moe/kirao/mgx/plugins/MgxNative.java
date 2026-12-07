package moe.kirao.mgx.plugins;

import android.util.Log;
import java.lang.reflect.Member;

public final class MgxNative {
  private static final String TAG = "MgxNative";
  private static volatile boolean initialized;
  private static volatile Throwable initError;

  private MgxNative () { }

  public static boolean init () {
    if (initialized) {
      return true;
    }
    synchronized (MgxNative.class) {
      if (initialized) {
        return true;
      }
      if (initError != null) {
        Log.e(TAG, "init: already failed earlier: " + initError);
        return false;
      }
      try {
        Log.i(TAG, "nativeInit: calling...");
        applyHiddenApiExemptions();
        initialized = nativeInit();
        Log.i(TAG, "nativeInit -> " + initialized);
        if (!initialized) {
          initError = new IllegalStateException("lsplant init failed");
        }
      } catch (Throwable t) {
        initError = t;
        Log.e(TAG, "lsplant init failed", t);
      }
      return initialized;
    }
  }

  public static boolean isAvailable () {
    return init();
  }

  private static void applyHiddenApiExemptions () {
    try {
      org.lsposed.hiddenapibypass.HiddenApiBypass.setHiddenApiExemptions("");
      Log.i(TAG, "hiddenapibypass exemptions applied");
    } catch (Throwable t) {
      Log.w(TAG, "hiddenapibypass failed (lsplant init will likely fail)", t);
    }
  }

  @SuppressWarnings ("unused")
  public static boolean deoptimize (Member method) {
    if (!init()) {
      return false;
    }
    try {
      return nativeDeoptimize(method);
    } catch (Throwable t) {
      Log.e(TAG, "deoptimize failed", t);
      return false;
    }
  }

  private static native boolean nativeInit ();
  private static native boolean nativeDeoptimize (Member method);

  @SuppressWarnings ("unused")
  public static byte[] decompressXz (byte[] compressed) throws java.io.IOException {
    try (org.tukaani.xz.XZInputStream in = new org.tukaani.xz.XZInputStream(
      new java.io.ByteArrayInputStream(compressed))) {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(1 << 22);
      byte[] buf = new byte[65536];
      int read;
      while ((read = in.read(buf)) != -1) {
        out.write(buf, 0, read);
      }
      return out.toByteArray();
    }
  }
}
