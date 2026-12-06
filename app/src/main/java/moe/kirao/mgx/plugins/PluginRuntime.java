/*
 * One QuickJS runtime per enabled plugin on its own pthread.
 * Disabled plugins have their runtime destroyed entirely.
 * Host->plugin hook callbacks that need a value back are
 * synchronous with a hard timeout. Anything async is resolved
 * through Promises
 */
package moe.kirao.mgx.plugins;

import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PluginRuntime {
  private static final String TAG = "PluginRuntime";

  private final String pluginId;
  private final File sourceFile;
  private final File storageFile;
  private final String bootstrap;
  private final AtomicBoolean started = new AtomicBoolean(false);
  private volatile long nativePointer;
  private volatile Throwable startError;

  public PluginRuntime(String pluginId, File sourceFile, File storageFile, String bootstrap) {
    this.pluginId = pluginId;
    this.sourceFile = sourceFile;
    this.storageFile = storageFile;
    this.bootstrap = bootstrap;
  }

  public String getPluginId() {
    return pluginId;
  }

  public long getNativePointer() {
    return nativePointer;
  }

  public Throwable getStartError() {
    return startError;
  }

  public synchronized void start(String pluginCode) {
    if (started.getAndSet(true)) {
      return;
    }
    try {
      nativePointer = QuickJS.createRuntime();
      PluginBridge.instance().addRuntime(this);
      loadKv();
      QuickJS.eval(nativePointer, bootstrap);
      QuickJS.eval(nativePointer, pluginCode);
      QuickJS.eval(nativePointer, "if (typeof __start === 'function') { __start(); }");
      callHookSync("__warmup__", "{}", 250);
    } catch (Throwable t) {
      startError = t;
      Log.e(TAG, "Plugin " + pluginId + " failed to start", t);
      stop();
    }
  }

  public synchronized void stop() {
    if (!started.compareAndSet(true, false)) {
      return;
    }
    long pointer = nativePointer;
    if (pointer != 0) {
      try {
        QuickJS.eval(pointer, "if (typeof __stop === 'function') { __stop(); }");
      } catch (Throwable t) {
        Log.w(TAG, "__stop failed for " + pluginId, t);
      }
    }
    nativePointer = 0;
    JavaHooker.unhookAll(pointer);
    JavaBridge.releaseAll(pointer);
    PluginBridge.instance().removeRuntime(pluginId);
    if (pointer != 0 && QuickJS.isAvailable()) {
      try {
        QuickJS.destroy(pointer);
      } catch (Throwable t) {
        Log.e(TAG, "Failed to destroy runtime for " + pluginId, t);
      }
    }
  }

  public boolean isRunning() {
    return started.get() && nativePointer != 0;
  }

  public void destroy() {
    stop();
  }

  public String callHookSync(String key, String payloadJson, int timeoutMs) {
    if (!isRunning()) {
      return null;
    }
    try {
      return QuickJS.dispatchSync(nativePointer, "__dispatchHook", "{\"key\":" + JSONObject.quote(key) + ",\"payload\":" + payloadJson + "}", timeoutMs);
    } catch (Throwable t) {
      Log.e(TAG, "dispatchSync failed for " + pluginId, t);
      return null;
    }
  }

  public void dispatchEvent(String type, String payloadJson) {
    if (!isRunning()) {
      return;
    }
    try {
      QuickJS.dispatch(nativePointer, QuickJS.DISPATCH_EVENT, type, payloadJson, null);
    } catch (Throwable t) {
      Log.e(TAG, "dispatchEvent failed for " + pluginId, t);
    }
  }

  private static final android.os.Handler TIMER_HANDLER = new android.os.Handler(android.os.Looper.getMainLooper());

  public void scheduleTimer(long delayMs) {
    final String id = pluginId;
    TIMER_HANDLER.postDelayed(() -> {
      PluginRuntime rt = PluginBridge.instance().findRuntimeById(id);
      if (rt != null) {
        rt.dispatchEvent("timer", "{}");
      }
    }, Math.max(0, delayMs));
  }

  // === per-plugin kv storage ===

  private final Map<String, String> kv = new HashMap<>();

  synchronized String storageGet(String key) {
    return kv.get(key);
  }

  synchronized void storageSet(String key, String value) {
    kv.put(key, value);
    persistKv();
  }

  private void persistKv() {
    try {
      JSONObject out = new JSONObject(kv);
      java.io.FileWriter writer = new java.io.FileWriter(storageFile, false);
      writer.write(out.toString());
      writer.close();
    } catch (IOException e) {
      Log.e(TAG, "Failed to persist kv for " + pluginId, e);
    }
  }

  void loadKv() {
    if (storageFile.exists()) {
      try (FileInputStream in = new FileInputStream(storageFile)) {
        byte[] bytes = new byte[(int) storageFile.length()];
        int read = in.read(bytes);
        JSONObject obj = new JSONObject(new String(bytes, 0, Math.max(0, read), StandardCharsets.UTF_8));
        java.util.Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
          String key = keys.next();
          kv.put(key, obj.optString(key));
        }
      } catch (Exception e) {
        Log.e(TAG, "Failed to load kv for " + pluginId, e);
      }
    }
  }

  public String readSource() throws IOException {
    try (FileInputStream in = new FileInputStream(sourceFile)) {
      byte[] bytes = new byte[(int) sourceFile.length()];
      int read = in.read(bytes);
      return new String(bytes, 0, Math.max(0, read), StandardCharsets.UTF_8);
    }
  }
}
