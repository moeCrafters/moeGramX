/*
 * LSPlant-based ART method hooking for plugins
 *
 * One HookEntry per target carries a priority-ordered subscriber list,
 * so several plugins can hook the same method without conflicting.
 * A plugin that throws, hangs, or has its runtime destroyed is automatically
 * suspended and unhooked while the app keeps running normally (crash isolation).
 * A before-callback may return:
 *   {"action":"proceed"} (default)
 *   {"action":"modify","args":[...]} (rewrite args)
 *   {"action":"replace","v":<value|handle>} (skip original + return)
 * An after-callback may return {"action":"replace","v":...} to rewrite the
 * result. Everything else continues the normal chain.
 */
package moe.kirao.mgx.plugins;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class JavaHooker {
  private static final String TAG = "JavaHooker";
  private static final int HOOK_TIMEOUT_MS = 5000;

  private static final Object lock = new Object();
  private static final List<HookEntry> entries = new ArrayList<>();
  private static final Map<Long, HookEntry> hookById = new HashMap<>();
  private static final Map<Long, Long> hookOwner = new HashMap<>();
  private static long hookIdCounter = 0;

  public static final class HookEntry {
    public final Member target;
    public final boolean isStatic;
    private final MgxHooker hooker;
    final List<Subscriber> subscribers = new ArrayList<>();
    volatile boolean dead;

    HookEntry (Member target) {
      this.target = target;
      this.isStatic = target instanceof Method && Modifier.isStatic(((Method) target).getModifiers());
      this.hooker = new MgxHooker(this);
    }

    public Object dispatch (Object[] args, Method backup) throws Throwable {
      Object receiver = !isStatic && args != null && args.length > 0 ? args[0] : null;
      List<Subscriber> subs = new ArrayList<>(subscribers);
      JavaBridge.beginTempScope();
      try {
        // === before callbacks ===
        for (Subscriber s : subs) {
          if (s.beforeKey == null) {
            continue;
          }
          JSONObject decision = dispatchSubscriber(s, this, "before", receiver, args, null);
          if (decision == null) {
            continue;
          }
          String action = decision.optString("action", "proceed");
          if ("replace".equals(action)) {
            Object v = decision.opt("v");
            JavaBridge.keep(v instanceof String ? (String) v : null);
            return unwrap(v);
          } else if ("modify".equals(action)) {
            JSONArray modArgs = decision.optJSONArray("args");
            if (modArgs != null) {
              Object[] newArgs = new Object[modArgs.length() + (isStatic ? 0 : 1)];
              if (!isStatic) {
                newArgs[0] = receiver;
              }
              int offset = isStatic ? 0 : 1;
              for (int i = 0; i < modArgs.length(); i++) {
                newArgs[i + offset] = JavaBridge.toJava(modArgs.opt(i));
              }
              args = newArgs;
              receiver = isStatic ? null : newArgs[0];
            }
          }
        }

        // === original call ===
        Object[] params = isStatic || args == null ? args : shiftArgs(args);
        Object result = backup.invoke(receiver, params);

        // === after callbacks ===
        for (Subscriber s : subs) {
          if (s.afterKey == null) {
            continue;
          }
          JSONObject decision = dispatchSubscriber(s, this, "after", receiver, args, result);
          if (decision != null && "replace".equals(decision.optString("action", ""))) {
            Object v = decision.opt("v");
            JavaBridge.keep(v instanceof String ? (String) v : null);
            return unwrap(v);
          }
        }
        return result;
      } catch (Throwable t) {
        Log.e(TAG, "hook dispatch failed, falling through to original", t);
        Object[] params = isStatic || args == null ? args : shiftArgs(args);
        return backup.invoke(receiver, params);
      } finally {
        JavaBridge.endTempScope();
      }
    }

    private static Object[] shiftArgs (Object[] args) {
      if (args == null || args.length == 0) {
        return args;
      }
      Object[] out = new Object[args.length - 1];
      System.arraycopy(args, 1, out, 0, out.length);
      return out;
    }
  }

  private static final class Subscriber {
    final String pluginId;
    final long hookId;
    final int priority;
    final String beforeKey;
    final String afterKey;
    final String receiverFilter;
    Subscriber (String pluginId, long hookId, int priority, String beforeKey, String afterKey, String receiverFilter) {
      this.pluginId = pluginId;
      this.hookId = hookId;
      this.priority = priority;
      this.beforeKey = beforeKey;
      this.afterKey = afterKey;
      this.receiverFilter = receiverFilter;
    }
  }

  private JavaHooker () { }

  public static long hook (long runtime, Class<?> cls, String methodName, String[] paramHints, int priority, String beforeKey, String afterKey, String receiverFilter) throws Throwable {
    if (!MgxNative.init()) {
      throw new IllegalStateException("lsplant unavailable");
    }
    PluginRuntime ownerRt = PluginBridge.instance().findRuntimeByNative(runtime);
    String pluginId = ownerRt != null ? ownerRt.getPluginId() : String.valueOf(runtime);
    Member target = findTarget(cls, methodName, paramHints);

    synchronized (lock) {
      HookEntry entry = null;
      for (HookEntry e : entries) {
        if (!e.dead && e.target.equals(target)) {
          entry = e;
          break;
        }
      }
      if (entry == null) {
        entry = new HookEntry(target);
        if (!entry.hooker.hook(target)) {
          throw new IllegalStateException("lsplant hook failed: " + target);
        }
        entries.add(entry);
      }
      entry.subscribers.add(new Subscriber(pluginId, ++hookIdCounter, priority, beforeKey, afterKey, receiverFilter));
      entry.subscribers.sort((a, b) -> Integer.compare(b.priority, a.priority));
      long id = hookIdCounter;
      hookById.put(id, entry);
      hookOwner.put(id, runtime);
      Log.i(TAG, "hook installed: " + cls.getName() + "." + methodName + " -> " + pluginId + " (id=" + id + ")");
      return id;
    }
  }

  private static Member findTarget (Class<?> cls, String methodName, String[] paramHints) throws NoSuchMethodException {
    if ("<init>".equals(methodName)) {
      for (Constructor<?> c : cls.getDeclaredConstructors()) {
        if (paramHints == null || matchParams(c.getParameterTypes(), paramHints)) {
          return c;
        }
      }
      throw new NoSuchMethodException(cls.getName() + ".<init>");
    }
    for (Method m : cls.getDeclaredMethods()) {
      if (!m.getName().equals(methodName)) {
        continue;
      }
      if (paramHints != null && !matchParams(m.getParameterTypes(), paramHints)) {
        continue;
      }
      return m;
    }
    throw new NoSuchMethodException(cls.getName() + "." + methodName);
  }

  private static boolean matchParams (Class<?>[] types, String[] hints) {
    if (types.length != hints.length) {
      return false;
    }
    for (int i = 0; i < types.length; i++) {
      if (hints[i].isEmpty()) {
        continue;
      }
      if (!types[i].getSimpleName().equals(hints[i]) && !types[i].getName().equals(hints[i])) {
        return false;
      }
    }
    return true;
  }

  public static void unhook (long hookId) {
    synchronized (lock) {
      hookOwner.remove(hookId);
      HookEntry entry = hookById.remove(hookId);
      if (entry != null) {
        removeSubscriber(entry, hookId);
        dropEntryIfUnused(entry);
      }
    }
  }

  private static void removeSubscriber (HookEntry entry, long hookId) {
    java.util.Iterator<Subscriber> it = entry.subscribers.iterator();
    while (it.hasNext()) {
      if (it.next().hookId == hookId) {
        it.remove();
        return;
      }
    }
  }

  public static void unhookAll (long runtime) {
    synchronized (lock) {
      List<Long> remove = new ArrayList<>();
      for (Long id : hookById.keySet()) {
        Long owner = hookOwner.get(id);
        if (owner == null || owner == runtime) {
          remove.add(id);
        }
      }
      for (long id : remove) {
        hookOwner.remove(id);
        HookEntry entry = hookById.remove(id);
        if (entry != null) {
          removeSubscriber(entry, id);
          dropEntryIfUnused(entry);
        }
      }
    }
  }

  private static void dropEntryIfUnused (HookEntry entry) {
    if (entry.subscribers.isEmpty()) {
      if (entry.hooker.unhook()) {
        entry.dead = true;
        entries.remove(entry);
      } else {
        Log.w(TAG, "unhook failed for " + entry.target + "; entry kept for reuse");
      }
    }
  }

  private static Object unwrap (Object jsonValue) {
    if (jsonValue == null || jsonValue == JSONObject.NULL) {
      return null;
    }
    if (jsonValue instanceof String) {
      Object o = JavaBridge.get((String) jsonValue);
      return o != null ? o : jsonValue;
    }
    return JavaBridge.toJava(jsonValue);
  }

  private static JSONObject dispatchSubscriber (Subscriber s, HookEntry entry, String phase, Object receiver, Object[] args, Object result) {
    if (s.receiverFilter != null && receiver != null && !s.receiverFilter.equals(receiver.getClass().getName())) {
      return null;
    }
    PluginRuntime rt = PluginBridge.instance().findRuntimeByPluginId(s.pluginId);
    if (rt == null || !rt.isRunning()) {
      return null;
    }
    try {
      JSONObject payload = new JSONObject();
      payload.put("phase", phase);
      payload.put("isStatic", entry.isStatic);
      payload.put("this", receiver != null ? JavaBridge.putTemp(receiver) : JSONObject.NULL);
      JSONArray arr = new JSONArray();
      Object[] params = args;
      if (params != null) {
        if (!entry.isStatic && params.length > 0) {
          Object[] shifted = new Object[params.length - 1];
          System.arraycopy(params, 1, shifted, 0, shifted.length);
          params = shifted;
        }
        for (Object p : params) {
          arr.put(JavaBridge.fromJava(p));
        }
      }
      payload.put("args", arr);
      payload.put("result", result != null ? JavaBridge.fromJava(result) : JSONObject.NULL);
      String response = rt.callHookSync("before".equals(phase) ? s.beforeKey : s.afterKey, payload.toString(), HOOK_TIMEOUT_MS);
      if (response == null) {
        PluginManager.suspendPlugin(s.pluginId, "hook timed out or runtime died");
        return null;
      }
      if (response.startsWith("\u0001REENTRANT\u0001")) {
        Log.w(TAG, "re-entrant hook dispatch skipped: " + entry.target);
        return null;
      }
      if (response.startsWith("\u0001ERR\u0001")) {
        PluginManager.suspendPlugin(s.pluginId, "hook error: " + response.substring(5));
        return null;
      }
      return new JSONObject(response);
    } catch (Throwable t) {
      Log.e(TAG, "hook dispatch failed", t);
      PluginManager.suspendPlugin(s.pluginId, "hook dispatch: " + t);
      return null;
    }
  }
}
