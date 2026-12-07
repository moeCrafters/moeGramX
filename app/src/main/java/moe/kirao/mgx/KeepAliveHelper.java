package moe.kirao.mgx;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.SparseArray;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.service.BaseForegroundService;
import org.thunderdog.challegram.service.FetchNotificationService;
import org.thunderdog.challegram.telegram.GlobalAccountListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.telegram.TdlibNotificationManager;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

public class KeepAliveHelper {
  private static final String CHANNEL_ID = "keep_alive";

  private static final int STATE_STOPPED = 0, STATE_STARTING = 1, STATE_RUNNING = 2;

  private static volatile int state = STATE_STOPPED;
  private static long currentTaskId = -1;
  private static SparseArray<Tdlib> references = new SparseArray<>();

  private static final GlobalAccountListener accountListener = new GlobalAccountListener() {
    @Override
    public void onAccountSwitched (TdlibAccount newAccount, TdApi.User profile, int reason, TdlibAccount oldAccount) {
      postSync();
    }

    @Override
    public void onAuthorizationStateChanged (TdlibAccount account, TdApi.AuthorizationState authorizationState, int status) {
      postSync();
    }

    @Override
    public void onActiveAccountAdded (TdlibAccount account, int position) {
      postSync();
    }

    @Override
    public void onActiveAccountRemoved (TdlibAccount account, int position) {
      postSync();
    }
  };

  /**
   * Until the user picks a value, the background connection is on when this build can't get pushes on the device.
   */
  public static boolean isEnabled () {
    Boolean enabled = MoexConfig.instance().getKeepAliveService();
    return enabled != null ? enabled : !TdlibNotificationManager.hasRemotePushService();
  }

  public static boolean isActive () {
    return state != STATE_STOPPED;
  }

  public static void sync (Context context) {
    if (isEnabled() && hasNotifyingAccounts()) {
      if (state == STATE_RUNNING) {
        updateReferences();
      } else if (state == STATE_STOPPED) {
        state = STATE_STARTING;
        currentTaskId--;
        if (!BaseForegroundService.startForegroundService(context, newStartIntent(context, currentTaskId), currentTaskId, TdlibAccount.NO_ID)) {
          state = STATE_STOPPED;
        }
      }
    } else {
      MoexConfig.instance().setKeepAliveServiceStarted(false);
      if (state != STATE_STOPPED) {
        if (!FetchNotificationService.stopForegroundTask(context, currentTaskId, TdlibAccount.NO_ID)) {
          context.stopService(new Intent(context, FetchNotificationService.class));
        }
        setStopped();
      }
    }
  }

  private static boolean hasNotifyingAccounts () {
    for (TdlibAccount account : TdlibManager.instance()) {
      if (account.allowNotifications()) {
        return true;
      }
    }
    return false;
  }

  private static void postSync () {
    UI.post(() -> sync(AppContext.get()));
  }

  private static Intent newStartIntent (Context context, long taskId) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      android.app.NotificationChannel channel = new android.app.NotificationChannel(CHANNEL_ID, Lang.getString(R.string.KeepAliveService), NotificationManager.IMPORTANCE_MIN);
      channel.setShowBadge(false);
      ((NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(channel);
    }
    return BaseForegroundService.newStartIntent(FetchNotificationService.class, context,
      Lang.getString(R.string.KeepAliveServiceTitle), Lang.getString(R.string.KeepAliveServiceText), CHANNEL_ID, R.drawable.baseline_sync_white_24,
      taskId, TdlibAccount.NO_ID, true, Intents.ACTION_OPEN_KEEP_ALIVE_SETTINGS, success -> onStarted(taskId, success)
    );
  }

  private static void onStarted (long taskId, boolean success) {
    if (taskId != currentTaskId || state != STATE_STARTING) {
      return;
    }
    if (!success) {
      setStopped();
      return;
    }
    state = STATE_RUNNING;
    MoexConfig.instance().setKeepAliveServiceStarted(true);
    TdlibManager.instance().global().addAccountListener(accountListener);
    sync(AppContext.get());
    notifyStateChanged();
  }

  public static @Nullable Intent newRestartIntent (Context context) {
    if (state != STATE_STOPPED) {
      setStopped(); // Whatever was tracked went away with the service
    }
    if (!isEnabled() || !hasNotifyingAccounts()) {
      return null;
    }
    state = STATE_STARTING;
    currentTaskId--;
    return newStartIntent(context, currentTaskId);
  }

  public static void onServiceDestroyed () {
    if (state == STATE_RUNNING) {
      setStopped();
    }
  }

  private static void setStopped () {
    if (state == STATE_RUNNING) {
      TdlibManager.instance().global().removeAccountListener(accountListener);
      releaseReferences();
    }
    state = STATE_STOPPED;
    notifyStateChanged();
  }

  private static void updateReferences () {
    SparseArray<Tdlib> newReferences = new SparseArray<>();
    for (TdlibAccount account : TdlibManager.instance()) {
      if (account.allowNotifications()) {
        Tdlib tdlib = references.get(account.id);
        if (tdlib != null) {
          references.remove(account.id);
        } else {
          tdlib = account.tdlib();
          tdlib.incrementKeepAliveReferenceCount();
        }
        newReferences.put(account.id, tdlib);
      }
    }
    releaseReferences();
    references = newReferences;
  }

  private static void releaseReferences () {
    for (int i = 0; i < references.size(); i++) {
      references.valueAt(i).decrementKeepAliveReferenceCount();
    }
    references.clear();
  }

  private static void notifyStateChanged () {
    TdlibManager.instance().global().notifyResolvableProblemAvailabilityMightHaveChanged();
  }

  public static class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive (Context context, Intent intent) {
      String action = intent.getAction();
      if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
        AppContext.init(context.getApplicationContext());
        if (MoexConfig.instance().wasKeepAliveServiceStarted()) {
          sync(context);
        }
      }
    }
  }
}
