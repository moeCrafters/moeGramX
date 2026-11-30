package moe.kirao.mgx.plugins;

import java.lang.reflect.Member;
import java.lang.reflect.Method;

public final class MgxHooker {
  public Method backup;
  private Member target;
  private final JavaHooker.HookEntry entry;

  public MgxHooker (JavaHooker.HookEntry entry) {
    this.entry = entry;
  }

  public Object callback (Object[] args) throws Throwable {
    return entry.dispatch(args, backup);
  }

  boolean hook (Member target) {
    this.target = target;
    try {
      Method callback = MgxHooker.class.getDeclaredMethod("callback", Object[].class);
      callback.setAccessible(true);
      Method backupMethod = doHook(target, callback);
      if (backupMethod == null) {
        return false;
      }
      backupMethod.setAccessible(true);
      this.backup = backupMethod;
      return true;
    } catch (Throwable t) {
      android.util.Log.e("MgxHooker", "hook failed: " + target, t);
      return false;
    }
  }

  boolean unhook () {
    try {
      boolean ok = doUnhook(target);
      if (!ok) {
        android.util.Log.w("MgxHooker", "lsplant UnHook returned false for " + target);
      }
      return ok;
    } catch (Throwable t) {
      android.util.Log.e("MgxHooker", "unhook failed", t);
      return false;
    }
  }

  private native Method doHook (Member original, Method callback);
  private native boolean doUnhook (Member target);
}
