package moe.kirao.mgx.plugins;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import org.thunderdog.challegram.R;
import org.json.JSONArray;
import org.json.JSONObject;


import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PluginManager {
  private static final String DIR_NAME = "mgx_plugins";
  private static final String META_FILE = "plugins.json";

  private static volatile PluginManager instance;

  public static PluginManager instance () {
    if (instance == null) {
      synchronized (PluginManager.class) {
        if (instance == null) {
          instance = new PluginManager();
        }
      }
    }
    return instance;
  }

  public static final class InstalledPlugin {
    public final String id;
    public final File sourceFile;
    public boolean enabled;
    public String name;
    public String error;

    InstalledPlugin (String id, File sourceFile, boolean enabled, String name, String error) {
      this.id = id;
      this.sourceFile = sourceFile;
      this.enabled = enabled;
      this.name = name;
      this.error = error;
    }
  }

  private final Map<String, InstalledPlugin> plugins = new HashMap<>();
  private Context appContext;

  private PluginManager () { }

  public synchronized void init (Context context) {
    if (appContext != null) {
      return;
    }
    appContext = context.getApplicationContext();
    loadMetadata();
    int enabled = 0;
    for (InstalledPlugin p : plugins.values()) {
      if (p.enabled) {
        enabled++;
      }
    }
    Log.i(TAG, "init: " + plugins.size() + " plugin(s) installed, " + enabled + " enabled");
    registerSafeModeShortcut(appContext);
  }

  // === safe mode ===

  private static final String SAFE_PREFS = "mgx_plugin_safe";
  private static final String ACTION_SAFE_MODE = "moe.kirao.mgx.SAFE_MODE";

  public static void registerSafeModeShortcut (Context context) {
    if (android.os.Build.VERSION.SDK_INT < 25) {
      return;
    }
    try {
      android.content.pm.ShortcutManager sm = context.getSystemService(android.content.pm.ShortcutManager.class);
      Intent intent = new Intent(ACTION_SAFE_MODE);
      intent.setClassName(context, "org.thunderdog.challegram.MainActivity");
      android.content.pm.ShortcutInfo info = new android.content.pm.ShortcutInfo.Builder(context, "mgx_safe_mode")
        .setShortLabel(context.getString(R.string.MoexSafeModeShortcut))
        .setLongLabel(context.getString(R.string.MoexSafeModeShortcutLong))
        .setIcon(android.graphics.drawable.Icon.createWithResource(context, R.drawable.baseline_extension_24))
        .setIntent(intent)
        .build();
      sm.setDynamicShortcuts(java.util.Collections.singletonList(info));
    } catch (Throwable t) {
      Log.e(TAG, "failed to register safe mode shortcut", t);
    }
  }

  private volatile boolean safeModeActive;

  public static void requestSafeModeRestart (Context context) {
    context.getSharedPreferences(SAFE_PREFS, Context.MODE_PRIVATE)
      .edit().putBoolean("safeModeOnce", true).commit(); // non-async, intended
    Log.w(TAG, "safe mode requested via launcher shortcut; restarting");
    // relaunch, then kill. the fresh process will see the flag
    Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
    if (launch != null) {
      launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
      context.startActivity(launch);
    }
    Runtime.getRuntime().exit(0);
  }

  public static boolean consumeSafeModeOnce () {
    android.content.SharedPreferences prefs = PluginManager.instance().appContext
      .getSharedPreferences(SAFE_PREFS, Context.MODE_PRIVATE);
    if (prefs.getBoolean("safeModeOnce", false)) {
      prefs.edit().remove("safeModeOnce").commit(); // non-async, intended
      instance().safeModeActive = true;
      Log.w(TAG, "safe mode active, skipping plugin startup");
      return true;
    }
    return false;
  }

  public boolean isSafeMode () {
    return safeModeActive;
  }

  public synchronized void exitSafeMode () {
    safeModeActive = false;
    startEnabledPlugins();
  }

  private static final String TAG = "PluginManager";

  public String loadBootstrap () throws IOException {
    try (java.io.InputStream in = appContext.getAssets().open("mgx/bootstrap.js")) {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      byte[] buffer = new byte[8192];
      int read;
      while ((read = in.read(buffer)) != -1) {
        out.write(buffer, 0, read);
      }
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
  }

  private File pluginsDir () {
    File dir = new File(appContext.getFilesDir(), DIR_NAME);
    if (!dir.exists() && !dir.mkdirs()) {
      Log.e("PluginManager", "Failed to create plugins dir");
    }
    return dir;
  }

  private File metadataFile () {
    return new File(pluginsDir(), META_FILE);
  }

  private void loadMetadata () {
    plugins.clear();
    File meta = metadataFile();
    if (!meta.exists()) {
      return;
    }
    try (FileInputStream in = new FileInputStream(meta)) {
      byte[] bytes = new byte[(int) meta.length()];
      int read = in.read(bytes);
      JSONArray arr = new JSONArray(new String(bytes, 0, Math.max(0, read), StandardCharsets.UTF_8));
      for (int i = 0; i < arr.length(); i++) {
        JSONObject obj = arr.getJSONObject(i);
        String id = obj.getString("id");
        File source = new File(pluginsDir(), id + ".js");
        if (source.exists()) {
          plugins.put(id, new InstalledPlugin(id, source, obj.optBoolean("enabled", false), obj.optString("name", id), obj.optString("error", null)));
        }
      }
    } catch (Exception e) {
      Log.e("PluginManager", "Failed to load plugin metadata", e);
    }
  }

  private void saveMetadata () {
    JSONArray arr = new JSONArray();
    for (InstalledPlugin p : plugins.values()) {
      JSONObject obj = new JSONObject();
      try {
        obj.put("id", p.id);
        obj.put("enabled", p.enabled);
        obj.put("name", p.name);
        if (p.error != null) {
          obj.put("error", p.error);
        }
      } catch (Exception ignored) { }
      arr.put(obj);
    }
    try (OutputStream out = new FileOutputStream(metadataFile(), false)) {
      out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      Log.e("PluginManager", "Failed to save plugin metadata", e);
    }
  }

  public synchronized String install (String displayName, InputStream in) throws IOException {
    String id = sanitizeId(displayName);
    File target = new File(pluginsDir(), id + ".js");
    try (OutputStream out = new FileOutputStream(target, false)) {
      byte[] buffer = new byte[8192];
      int read;
      while ((read = in.read(buffer)) != -1) {
        out.write(buffer, 0, read);
      }
    }
    InstalledPlugin plugin = new InstalledPlugin(id, target, true, displayName, null);
    plugins.put(id, plugin);
    saveMetadata();
    if (!safeModeActive) {
      startPlugin(plugin);
    }
    return id;
  }

  private String sanitizeId (String name) {
    String base = name;
    int dot = base.lastIndexOf('.');
    if (dot > 0) {
      base = base.substring(0, dot);
    }
    StringBuilder sb = new StringBuilder();
    for (char c : base.toCharArray()) {
      sb.append(Character.isLetterOrDigit(c) || c == '_' || c == '-' ? c : '_');
    }
    if (sb.length() == 0) {
      sb.append("plugin");
    }
    String id = sb.toString();
    while (plugins.containsKey(id)) {
      id += "_";
    }
    return id;
  }

  public synchronized List<InstalledPlugin> getPlugins () {
    return new ArrayList<>(plugins.values());
  }

  public synchronized void setEnabled (String id, boolean enabled) {
    InstalledPlugin p = plugins.get(id);
    if (p == null) {
      return;
    }
    p.enabled = enabled;
    if (safeModeActive) {
      saveMetadata();
      return;
    }
    if (enabled) {
      startPlugin(p);
    } else {
      PluginRuntime rt = runtimeFor(id);
      if (rt != null) {
        rt.destroy();
      }
      p.error = null;
    }
    saveMetadata();
  }

  public synchronized void restart (String id) {
    InstalledPlugin p = plugins.get(id);
    if (p == null || safeModeActive) {
      return;
    }
    PluginRuntime rt = runtimeFor(id);
    if (rt != null) {
      rt.destroy();
    }
    p.error = null;
    startPlugin(p);
    saveMetadata();
  }

  public synchronized void uninstall (String id) {    InstalledPlugin p = plugins.remove(id);
    if (p != null) {
      PluginRuntime rt = runtimeFor(id);
      if (rt != null) {
        rt.destroy();
      }
      //noinspection ResultOfMethodCallIgnored
      p.sourceFile.delete();
      File kvFile = new File(pluginsDir(), id + ".kv.json");
      //noinspection ResultOfMethodCallIgnored
      kvFile.delete();
      saveMetadata();
    }
  }

  public static void suspendPlugin (String id, String reason) {
    instance().suspendPluginImpl(id, reason);
  }

  private synchronized void suspendPluginImpl (String id, String reason) {
    InstalledPlugin p;
    synchronized (this) {
      p = plugins.get(id);
      if (p == null || !p.enabled) {
        return;
      }
      p.error = "suspended: " + reason;
      PluginRuntime rt = runtimeFor(id);
      if (rt != null) {
        rt.destroy();
      }
      saveMetadata();
    }
    Log.e("PluginManager", "Plugin " + id + " suspended: " + reason);
  }

  private PluginRuntime runtimeFor (String id) {
    return PluginBridge.instance().findRuntimeById(id);
  }

  private void startPlugin (InstalledPlugin p) {
    if (!QuickJS.isAvailable()) {
      p.error = "QuickJS runtime unavailable";
      Log.e(TAG, "Cannot start plugin " + p.id + ": libqjsplugin missing");
      return;
    }
    Log.i(TAG, "starting plugin " + p.id + " (" + p.sourceFile + ")");
    PluginRuntime rt;
    try {
      rt = new PluginRuntime(p.id, p.sourceFile, new File(pluginsDir(), p.id + ".kv.json"), loadBootstrap());
    } catch (IOException e) {
      p.error = "Failed to load JS bootstrap";
      Log.e(TAG, "Failed to load JS bootstrap", e);
      return;
    }
    try {
      String code = rt.readSource();
      rt.start(code);
      Throwable startError = rt.getStartError();
      p.error = startError != null ? startError.getMessage()
        : (rt.isRunning() ? null : "failed to start");
      if (p.error == null) {
        Log.i(TAG, "plugin " + p.id + " started");
      } else {
        Log.e(TAG, "plugin " + p.id + " start error: " + p.error);
      }
    } catch (IOException e) {
      p.error = "Failed to read plugin source";
      Log.e(TAG, "Failed to read plugin source", e);
    }
  }

  public synchronized void startEnabledPlugins () {
    ArrayList<InstalledPlugin> toStart = new ArrayList<>();
    for (InstalledPlugin p : plugins.values()) {
      if (p.enabled) {
        toStart.add(p);
      }
    }
    for (InstalledPlugin p : toStart) {
      if (!p.enabled) {
        continue;
      }
      startPlugin(p);
    }
  }

  static String jniBridge (long nativePointer, String kind, String payloadJson) {
    return PluginBridge.jniBridge(nativePointer, kind, payloadJson);
  }
}
