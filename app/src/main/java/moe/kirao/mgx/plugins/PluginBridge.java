package moe.kirao.mgx.plugins;

import android.util.Log;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

public final class PluginBridge {
  private static volatile PluginBridge instance;

  private final Map<String, PluginRuntime> runtimes = new HashMap<>();

  private PluginBridge () { }

  public static PluginBridge instance () {
    if (instance == null) {
      synchronized (PluginBridge.class) {
        if (instance == null) {
          instance = new PluginBridge();
        }
      }
    }
    return instance;
  }

  public synchronized void addRuntime (PluginRuntime runtime) {
    runtimes.put(runtime.getPluginId(), runtime);
  }

  public synchronized void removeRuntime (String pluginId) {
    runtimes.remove(pluginId);
  }

  public synchronized PluginRuntime findRuntimeById (String pluginId) {
    return runtimes.get(pluginId);
  }

  public synchronized PluginRuntime findRuntimeByPluginId (String pluginId) {
    return runtimes.get(pluginId);
  }

  public synchronized PluginRuntime findRuntimeByNative (long nativePointer) {
    for (PluginRuntime rt : runtimes.values()) {
      if (rt.getNativePointer() == nativePointer) {
        return rt;
      }
    }
    return null;
  }

  static String jniBridge (long nativePointer, String kind, String payloadJson) {
    PluginRuntime rt = instance().findRuntimeByNative(nativePointer);
    if (rt == null) {
      return "{}";
    }
    try {
      JSONObject request = payloadJson != null ? new JSONObject(payloadJson) : new JSONObject();
      switch (kind != null ? kind : "") {
        case "java":
          return JavaBridge.dispatch(nativePointer, request);
        case "storage.get":
          return new JSONObject().put("value", rt.storageGet(request.optString("key", ""))).toString();
        case "storage.set":
          rt.storageSet(request.optString("key", ""), request.optString("value", ""));
          return "{}";
        case "plugin.error":
          Log.w("mgx-plugin[" + rt.getPluginId() + "]", request.optString("message", ""));
          return "{}";
        case "time.now":
          return new JSONObject().put("ms", System.currentTimeMillis()).toString();
        case "time.schedule":
          rt.scheduleTimer(request.optLong("ms", 0));
          return "{}";
        default:
          return new JSONObject().put("err", "unknown bridge kind: " + kind).toString();
      }
    } catch (Throwable t) {
      Log.e("PluginBridge", "bridge call failed (kind=" + kind + ")", t);
      try {
        return new JSONObject().put("err", String.valueOf(t)).toString();
      } catch (Exception ignored) {
        return "{}";
      }
    }
  }
}
