/*
 * Low-level JS to Java reflection bridge
 *
 * Plugins receive Java objects as handles ("@h<id>").
 * Everything is driven through a JSON protocol:
 *   find {name} -> {h: classHandle}
 *   new {cls, args} -> {h} | {v} | {err}
 *   static {cls, method, args} -> ...
 *   call {h, method, args} -> ...
 *   get {h?|cls, name} -> ...
 *   set {h?|cls, name, v} -> {}
 *   release {h} -> {}
 *   hook {cls, method, params, priority, beforeKey, afterKey} -> {hookId}
 *   unhook {hookId} -> {}
 */
package moe.kirao.mgx.plugins;

import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import android.util.LongSparseArray;

public final class JavaBridge {
  private static final String TAG = "JavaBridge";
  public static final String HANDLE_PREFIX = "@h";

  private static final AtomicLong nextId = new AtomicLong(1);
  private static final LongSparseArray<Entry> objects = new LongSparseArray<>();

  private static final class Entry {
    final Object object;
    final long runtime;
    Entry (Object object, long runtime) {
      this.object = object;
      this.runtime = runtime;
    }
  }

  private static final ThreadLocal<List<Long>> tempScope = new ThreadLocal<>();

  private JavaBridge () { }

  public static long put (Object object, long runtime) {
    long id = nextId.getAndIncrement();
    synchronized (objects) {
      objects.put(id, new Entry(object, runtime));
    }
    return id;
  }

  public static String putHandle (Object object, long runtime) {
    return HANDLE_PREFIX + put(object, runtime);
  }

  public static Object get (String handle) {
    if (handle == null || !handle.startsWith(HANDLE_PREFIX)) {
      return null;
    }
    try {
      long id = Long.parseLong(handle.substring(HANDLE_PREFIX.length()));
      synchronized (objects) {
        Entry e = objects.get(id);
        return e != null ? e.object : null;
      }
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  public static void release (String handle) {
    if (handle == null || !handle.startsWith(HANDLE_PREFIX)) {
      return;
    }
    try {
      long id = Long.parseLong(handle.substring(HANDLE_PREFIX.length()));
      synchronized (objects) {
        objects.remove(id);
      }
    } catch (NumberFormatException ignored) { }
  }

  public static void releaseAll (long runtime) {
    synchronized (objects) {
      for (int i = objects.size() - 1; i >= 0; i--) {
        if (objects.valueAt(i).runtime == runtime) {
          objects.removeAt(i);
        }
      }
    }
  }

  static void beginTempScope () {
    tempScope.set(new ArrayList<>());
  }

  static void endTempScope () {
    List<Long> list = tempScope.get();
    if (list != null) {
      synchronized (objects) {
        for (long id : list) {
          objects.remove(id);
        }
      }
      tempScope.remove();
    }
  }

  static String putTemp (Object object) {
    long id = put(object, 0);
    List<Long> list = tempScope.get();
    if (list != null) {
      list.add(id);
    }
    return HANDLE_PREFIX + id;
  }

  public static void keep (String handle) {
    if (handle == null || !handle.startsWith(HANDLE_PREFIX)) {
      return;
    }
    List<Long> list = tempScope.get();
    if (list == null) {
      return;
    }
    try {
      long id = Long.parseLong(handle.substring(HANDLE_PREFIX.length()));
      list.remove(id);
    } catch (NumberFormatException ignored) { }
  }

  public static Object toJava (Object value) {
    if (value == null || value == JSONObject.NULL) {
      return null;
    }
    if (value instanceof String) {
      String s = (String) value;
      if (s.startsWith(HANDLE_PREFIX)) {
        Object obj = get(s);
        if (obj != null) {
          return obj;
        }
        throw new IllegalArgumentException("stale handle: " + s);
      }
      return s;
    }
    if (value instanceof Boolean) {
      return value;
    }
    if (value instanceof Integer || value instanceof Long || value instanceof Double) {
      return value;
    }
    throw new IllegalArgumentException("unsupported arg type: " + value.getClass().getSimpleName());
  }

  public static Object fromJava (Object value) {
    try {
      if (value == null) {
        return JSONObject.NULL;
      }
      if (value instanceof Integer || value instanceof Boolean || value instanceof String) {
        return value;
      }
      if (value instanceof Long) {
        // beyond JS safe integer range, send as string
        long l = (Long) value;
        return l >= -9007199254740991L && l <= 9007199254740991L ? (Object) l : String.valueOf(l);
      }
      if (value instanceof Character) {
        return String.valueOf(value);
      }
      if (value instanceof Number) {
        return ((Number) value).doubleValue();
      }
      return putTemp(value);
    } catch (Throwable t) {
      return JSONObject.NULL;
    }
  }

  static Class<?> findClass (String name) throws ClassNotFoundException {
    if (name.endsWith("[]")) {
      return Class.forName("[L" + name.substring(0, name.length() - 2) + ";", false, JavaBridge.class.getClassLoader());
    }
    switch (name) {
      case "int": return int.class;
      case "long": return long.class;
      case "boolean": return boolean.class;
      case "byte": return byte.class;
      case "short": return short.class;
      case "char": return char.class;
      case "float": return float.class;
      case "double": return double.class;
      case "void": return void.class;
      default: return Class.forName(name, false, JavaBridge.class.getClassLoader());
    }
  }

  private static Object[] toArgArray (JSONArray args) {
    if (args == null) {
      return new Object[0];
    }
    Object[] out = new Object[args.length()];
    for (int i = 0; i < args.length(); i++) {
      out[i] = toJava(args.opt(i));
    }
    return out;
  }

  // reflection lookup cache
  private static final java.util.Map<Class<?>, Object[]> memberCache = new java.util.HashMap<>();
  private static Object[] cachedMembers (Class<?> cls) {
    synchronized (memberCache) {
      Object[] cached = memberCache.get(cls);
      if (cached == null) {
        cached = new Object[]{cls.getDeclaredMethods(), cls.getDeclaredConstructors()};
        memberCache.put(cls, cached);
      }
      return cached;
    }
  }

  private static Member findMember (Class<?> cls, String name, int argCount, String[] paramHints, boolean isStatic, Object[] args) throws NoSuchMethodException {
    Method best = null;
    Constructor<?> bestCtor = null;
    int bestPenalty = Integer.MAX_VALUE;
    // walk the class hierarchy so inherited methods (e.g. RecyclerView.getAdapter on a CustomRecyclerView receiver) resolve too
    for (Class<?> c = cls; c != null && (best == null || bestPenalty > 0); c = c.getSuperclass()) {
      Method[] declared = (Method[]) cachedMembers(c)[0];
      for (Method m : declared) {
      if (!m.getName().equals(name) || m.getParameterCount() != argCount) {
        continue;
      }
      if (isStatic && !Modifier.isStatic(m.getModifiers())) {
        continue;
      }
      m.setAccessible(true);
      if (paramHints != null && matchesHints(m.getParameterTypes(), paramHints)) {
        return m;
      }
      int penalty = scoreMatch(m.getParameterTypes(), args);
      if (paramHints == null && penalty == 0) {
        return m; // perfect fit with the actual args
      }
      if (penalty < bestPenalty) {
        bestPenalty = penalty;
        best = m;
      }
    }
    }
    if (!isStatic && argCount >= 0) {
      Constructor<?>[] ctors = (Constructor<?>[]) cachedMembers(cls)[1];
      for (Constructor<?> c : ctors) {
        if (c.getParameterCount() != argCount) {
          continue;
        }
        c.setAccessible(true);
        if (paramHints != null && matchesHints(c.getParameterTypes(), paramHints)) {
          return c;
        }
        int penalty = scoreMatch(c.getParameterTypes(), args);
        if (paramHints == null && penalty == 0) {
          return c; // perfect fit with the actual args
        }
        if (penalty < bestPenalty) {
          bestPenalty = penalty;
          bestCtor = c;
        }
      }
    }
    if (isStatic) {
      throw new NoSuchMethodException(cls.getName() + "." + name + "/" + argCount);
    }
    if (best != null) {
      return best;
    }
    if (bestCtor != null) {
      return bestCtor;
    }
    throw new NoSuchMethodException(cls.getName() + "." + name + "/" + argCount);
  }

  private static int scoreMatch (Class<?>[] types, Object[] args) {
    if (args == null) {
      return 0;
    }
    int penalty = 0;
    for (int i = 0; i < types.length; i++) {
      Object a = i < args.length ? args[i] : null;
      Class<?> t = types[i];
      boolean tPrim = t.isPrimitive();
      if (a == null) {
        if (tPrim) penalty += 2; // null can't be a primitive
        continue;
      }
      boolean aNum = a instanceof Number, aStr = a instanceof String, aBool = a instanceof Boolean;
      if (aNum && (tPrim || Number.class.isAssignableFrom(t))) continue;
      if (aBool && (t == boolean.class || t == Boolean.class)) continue;
      if (aStr && (t == String.class || t == CharSequence.class || !tPrim)) continue;
      penalty += 2; // wrong kind
    }
    return penalty;
  }

  private static boolean matchesHints (Class<?>[] types, String[] hints) {
    if (types.length != hints.length) {
      return false;
    }
    for (int i = 0; i < types.length; i++) {
      String hint = hints[i];
      if (hint.isEmpty()) {
        continue;
      }
      if (!types[i].getSimpleName().equals(hint) && !types[i].getName().equals(hint)) {
        return false;
      }
    }
    return true;
  }

  private static Object invoke (Member member, Object receiver, Object[] args) throws Throwable {
    try {
      if (member instanceof Method) {
        return ((Method) member).invoke(receiver, args);
      } else {
        return ((Constructor<?>) member).newInstance(args);
      }
    } catch (InvocationTargetException e) {
      throw e.getCause() != null ? e.getCause() : e;
    }
  }

  // === protocol ===

  static String dispatch (long runtime, JSONObject request) {
    JSONObject out = new JSONObject();
    String op = request.optString("op", "");
    try {
      switch (op) {
        case "find": {
          Class<?> cls = findClass(request.getString("name"));
          out.put("h", putHandle(cls, runtime));
          break;
        }
        case "new": {
          Class<?> cls = resolveCls(request);
          Object[] args = toArgArray(request.optJSONArray("args"));
          Member m = findMember(cls, "<init>", args.length, hints(request), false, args);
          out.put("v", fromJava(invoke(m, null, args)));
          break;
        }
        case "static": {
          Class<?> cls = resolveCls(request);
          Object[] args = toArgArray(request.optJSONArray("args"));
          Member m = findMember(cls, request.getString("method"), args.length, hints(request), true, args);
          out.put("v", fromJava(invoke(m, null, args)));
          break;
        }
        case "call": {
          Object receiver = get(request.getString("h"));
          if (receiver == null) {
            throw new IllegalStateException("stale handle");
          }
          Class<?> cls = receiver.getClass();
          Object[] args = toArgArray(request.optJSONArray("args"));
          Member m = findMember(cls, request.getString("method"), args.length, hints(request), false, args);
          out.put("v", fromJava(invoke(m, receiver, args)));
          break;
        }
        case "get": {
          String name = request.getString("name");
          if (request.has("cls")) {
            Class<?> cls = resolveCls(request);
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            out.put("v", fromJava(f.get(null)));
          } else {
            Object receiver = get(request.getString("h"));
            Field f = receiver.getClass().getDeclaredField(name);
            f.setAccessible(true);
            out.put("v", fromJava(f.get(receiver)));
          }
          break;
        }
        case "set": {
          String name = request.getString("name");
          Object value = toJava(request.opt("v"));
          if (request.has("cls")) {
            Class<?> cls = resolveCls(request);
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, value);
          } else {
            Object receiver = get(request.getString("h"));
            Field f = receiver.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(receiver, value);
          }
          break;
        }
        case "release": {
          release(request.optString("h", null));
          break;
        }
        case "hook": {
          long hookId = JavaHooker.hook(
            runtime,
            resolveCls(request),
            request.optString("method", "<init>"),
            hints(request),
            request.optInt("priority", 0),
            request.optString("beforeKey", null),
            request.optString("afterKey", null)
          );
          out.put("hookId", hookId);
          break;
        }
        case "unhook": {
          JavaHooker.unhook(request.optLong("hookId", 0));
          break;
        }
        default:
          out.put("err", "unknown op: " + op);
      }
    } catch (Throwable t) {
      try {
        String message = t.getMessage() != null ? t.getMessage() : t.toString();
        out.put("err", message);
        Log.e(TAG, "op '" + op + "' failed: " + message, t);
      } catch (Exception ignored) { }
    }
    return out.toString();
  }

  private static @Nullable String[] hints (JSONObject request) {
    JSONArray params = request.optJSONArray("params");
    if (params == null) {
      return null;
    }
    String[] out = new String[params.length()];
    for (int i = 0; i < params.length(); i++) {
      out[i] = params.optString(i, "");
    }
    return out;
  }

  private static Class<?> resolveCls (JSONObject request) throws Exception {
    String cls = request.optString("cls", null);
    if (cls == null) {
      throw new IllegalArgumentException("missing cls");
    }
    if (cls.startsWith(HANDLE_PREFIX)) {
      Object o = get(cls);
      if (!(o instanceof Class)) {
        throw new IllegalArgumentException("not a class handle: " + cls);
      }
      return (Class<?>) o;
    }
    return findClass(cls);
  }
}
