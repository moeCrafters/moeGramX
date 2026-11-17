package moe.kirao.mgx;

import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.crashlytics.FirebaseCrashlytics;

import org.drinkmore.Tracer;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import me.vkryl.core.MathUtils;
import me.vkryl.core.reference.ReferenceList;
import me.vkryl.leveldb.LevelDB;
import moe.kirao.mgx.utils.SystemUtils;

public class MoexConfig {

  private static final int VERSION = 1;
  private static final AtomicBoolean hasInstance = new AtomicBoolean(false);
  private static volatile MoexConfig instance;
  private final LevelDB config;
  private static final String KEY_VERSION = "version";

  public static final String KEY_DISABLE_CAMERA_BUTTON = "disable_camera_button";
  public static final String KEY_DISABLE_RECORD_BUTTON = "disable_record_button";
  public static final String KEY_DISABLE_COMMANDS_BUTTON = "disable_commands_button";
  public static final String KEY_HIDE_STICKER_TIMESTAMP = "hide_sticker_timestamp";
  public static final String KEY_ALLOW_TEST_DC_LOGIN = "enable_features_button";
  public static final String KEY_HIDE_PHONE_NUMBER = "hide_phone_number";
  public static final String KEY_DISABLE_SEND_AS_BUTTON = "disable_send_as_button";
  private static final String KEY_ROUNDED_STICKERS = "rounded_stickers";
  public static final String KEY_STICKER_SHAPE = "sticker_shape";
  public static final String KEY_STICKER_SIZE = "sticker_size";
  public static final String KEY_STICKER_TIME_POSITION = "sticker_time_position";
  public static final String KEY_HIDE_MESSAGES_BADGE = "hide_messages_badge";
  public static final String KEY_CHANGE_SIZE_LIMIT = "change_size_limit";
  public static final String KEY_REMEMBER_SEND_OPTIONS = "remember_send_options";
  public static final String KEY_REMEMBER_SEND_OPTIONS_AUTHOR = "remember_send_options_author";
  public static final String KEY_REMEMBER_SEND_OPTIONS_CAPTIONS = "remember_send_options_captions";
  public static final String KEY_REMEMBER_SEND_OPTIONS_SOUND = "remember_send_options_sound";
  public static final String KEY_SQUARE_AVATAR = "square_avatar";
  public static final String KEY_BLUR_DRAWER = "blur_drawer";
  public static final String KEY_CHANGE_HEADER_TEXT = "change_header_text";
  public static final String KEY_TYPING_INSTEAD_CHOOSING = "typing_instead_choosing";
  public static final String KEY_DISABLE_REACTIONS = "disable_reactions";
  private static final String KEY_HIDE_BOTTOM_BAR = "hide_bottom_bar";
  public static final String KEY_CHANNEL_BOTTOM_ACTION = "channel_bottom_action";
  public static final String KEY_CHANNEL_BOTTOM_BAR_MODE = "channel_bottom_bar_mode";
  public static final String KEY_DARKEN_DRAWER = "darken_drawer";
  public static final String KEY_SILENT_MESSAGE = "silent_message";
  public static final String KEY_CHAT_QUICK_EDIT = "quick_edit";
  public static final String KEY_CHAT_QUICK_FEATURED = "quick_featured";

  public static final String KEY_ROUND_VIDEOS = "round_videos";
  public static final String KEY_DISABLE_PROXY_ON_VPN = "disable_proxy_on_vpn";
  public static final String KEY_AUTO_PAUSE_MEDIA_TYPES = "auto_pause_media_types";
  public static final String KEY_AUTO_PAUSE_RESUME = "auto_pause_resume_system_playback";
  public static final String KEY_HEADER_AVATAR = "header_avatar";
  public static final String KEY_CRASH_REPORTS = "crash_reports";
  public static final String KEY_KEEP_ALIVE_SERVICE = "keep_alive_service";
  private static final String KEY_KEEP_ALIVE_SERVICE_STARTED = "keep_alive_service_started";
  public static final String KEY_DRAWER_ITEMS = "drawer_items";
  public static final String KEY_DRAWER_ORDER = "drawer_order";

  public static final int START_WITH_FRONT = 0;
  public static final int START_WITH_REAR = 1;
  public static final int START_WITH_ASK = 2;

  public static final int AUTO_PAUSE_MEDIA_VOICE = 1;
  public static final int AUTO_PAUSE_MEDIA_ROUND = 1 << 1;
  public static final int AUTO_PAUSE_MEDIA_VIDEO = 1 << 2;
  public static final int AUTO_PAUSE_MEDIA_ALL =
    AUTO_PAUSE_MEDIA_VOICE | AUTO_PAUSE_MEDIA_ROUND | AUTO_PAUSE_MEDIA_VIDEO;

  public static final int SIZE_LIMIT_800 = 0;
  public static final int SIZE_LIMIT_1280 = 1;
  public static final int SIZE_LIMIT_2560 = 2;
  public static final int HEADER_TEXT_CHATS = 0;
  public static final int HEADER_TEXT_MOEX = 1;
  public static final int HEADER_TEXT_USERNAME = 2;
  public static final int HEADER_TEXT_NAME = 3;

  public static final int STICKER_SHAPE_DEFAULT = 0;
  public static final int STICKER_SHAPE_ROUNDED = 1;
  public static final int STICKER_SHAPE_BUBBLE = 2;

  public static final int STICKER_TIME_OVERLAY = 0;
  public static final int STICKER_TIME_BELOW = 1;
  public static final int STICKER_TIME_BESIDE = 2;

  public static final int STICKER_SIZE_MIN = 90;
  public static final int STICKER_SIZE_MAX = 250;
  public static final int STICKER_SIZE_STEP = 20;
  public static final int STICKER_SIZE_DEFAULT = 190;

  public static final int CHANNEL_BOTTOM_ACTION_DISCUSS = 0;
  public static final int CHANNEL_BOTTOM_ACTION_MUTE = 1;
  public static final int CHANNEL_BOTTOM_ACTION_DIRECT_MESSAGES = 2;

  public static final int CHANNEL_BOTTOM_BAR_COLLAPSE = 0;
  public static final int CHANNEL_BOTTOM_BAR_ROUND = 1;
  public static final int CHANNEL_BOTTOM_BAR_STATIC = 2;

  public static final int DRAWER_ITEM_PROFILE = 1;
  public static final int DRAWER_ITEM_CONTACTS = 1 << 1;
  public static final int DRAWER_ITEM_ARCHIVE = 1 << 2;
  public static final int DRAWER_ITEM_CALLS = 1 << 3;
  public static final int DRAWER_ITEM_SAVED_MESSAGES = 1 << 4;
  public static final int DRAWER_ITEM_QR_LOGIN = 1 << 5;
  public static final int DRAWER_ITEM_MOEX_SETTINGS = 1 << 6;
  public static final int DRAWER_ITEM_PROXY = 1 << 7;
  public static final int DRAWER_ITEM_HELP = 1 << 8;
  public static final int DRAWER_ITEM_NIGHT_MODE = 1 << 9;
  public static final int DRAWER_ITEM_SETTINGS = 1 << 10;
  public static final int DRAWER_ITEMS_DEFAULT =
    DRAWER_ITEM_CONTACTS | DRAWER_ITEM_ARCHIVE | DRAWER_ITEM_CALLS | DRAWER_ITEM_SAVED_MESSAGES |
    DRAWER_ITEM_PROXY | DRAWER_ITEM_HELP | DRAWER_ITEM_NIGHT_MODE;
  private static final int[] DRAWER_ORDER_DEFAULT = {
    DRAWER_ITEM_PROFILE, DRAWER_ITEM_CONTACTS, DRAWER_ITEM_CALLS, DRAWER_ITEM_ARCHIVE, DRAWER_ITEM_SAVED_MESSAGES,
    DRAWER_ITEM_QR_LOGIN, DRAWER_ITEM_SETTINGS, DRAWER_ITEM_MOEX_SETTINGS, DRAWER_ITEM_PROXY, DRAWER_ITEM_HELP
  };

  public static boolean disableCameraButton = instance().getBoolean(KEY_DISABLE_CAMERA_BUTTON, false);
  public static boolean disableRecordButton = instance().getBoolean(KEY_DISABLE_RECORD_BUTTON, false);
  public static boolean disableCommandsButton = instance().getBoolean(KEY_DISABLE_COMMANDS_BUTTON, false);
  public static boolean disableSendAsButton = instance().getBoolean(KEY_DISABLE_SEND_AS_BUTTON, false);
  public static boolean hideStickerTimestamp = instance().getBoolean(KEY_HIDE_STICKER_TIMESTAMP, false);
  public static boolean allowTestDcLogin = instance().getBoolean(KEY_ALLOW_TEST_DC_LOGIN, false);
  public static boolean hidePhoneNumber = instance().getBoolean(KEY_HIDE_PHONE_NUMBER, false);
  public static int stickerShape = instance().getInt(KEY_STICKER_SHAPE, instance().getBoolean(KEY_ROUNDED_STICKERS, false) ? STICKER_SHAPE_ROUNDED : STICKER_SHAPE_DEFAULT);
  public static int stickerSize = MathUtils.clamp(instance().getInt(KEY_STICKER_SIZE, STICKER_SIZE_DEFAULT), STICKER_SIZE_MIN, STICKER_SIZE_MAX);
  public static int stickerTimePosition = instance().getInt(KEY_STICKER_TIME_POSITION, STICKER_TIME_OVERLAY);
  public static boolean hideMessagesBadge = instance().getBoolean(KEY_HIDE_MESSAGES_BADGE, false);
  public static boolean rememberOptions = instance().getBoolean(KEY_REMEMBER_SEND_OPTIONS, false);
  public static boolean squareAvatar = instance().getBoolean(KEY_SQUARE_AVATAR, false);
  public static boolean blurDrawer = instance().getBoolean(KEY_BLUR_DRAWER, false);
  public static boolean typingInsteadChoosing = instance().getBoolean(KEY_TYPING_INSTEAD_CHOOSING, true);
  public static boolean disableReactions = instance().getBoolean(KEY_DISABLE_REACTIONS, false);
  public static int channelBottomAction = instance().getInt(KEY_CHANNEL_BOTTOM_ACTION, CHANNEL_BOTTOM_ACTION_DISCUSS);
  public static int channelBottomBarMode = instance().getInt(KEY_CHANNEL_BOTTOM_BAR_MODE, instance().getBoolean(KEY_HIDE_BOTTOM_BAR, false) ? CHANNEL_BOTTOM_BAR_ROUND : CHANNEL_BOTTOM_BAR_COLLAPSE);
  public static boolean darkenDrawer = instance().getBoolean(KEY_DARKEN_DRAWER, false);
  public static boolean silentMessage = instance().getBoolean(KEY_SILENT_MESSAGE, false);
  public static boolean quickEdit = instance().getBoolean(KEY_CHAT_QUICK_EDIT, false);
  public static boolean quickFeatured = instance().getBoolean(KEY_CHAT_QUICK_FEATURED, false);
  public static boolean disableProxyOnVpn = instance().getBoolean(KEY_DISABLE_PROXY_ON_VPN, false);
  public static boolean autoPauseResumeSystemPlayback = instance().getBoolean(KEY_AUTO_PAUSE_RESUME, false);
  public static boolean headerAvatar = instance().getBoolean(KEY_HEADER_AVATAR, false);
  public static boolean crashReports = instance().getBoolean(KEY_CRASH_REPORTS, true);
  public static int drawerItems = instance().getInt(KEY_DRAWER_ITEMS, DRAWER_ITEMS_DEFAULT);

  private MoexConfig () {
    File configDir = new File(AppContext.get().getFilesDir(), "moexconf");
    if (!configDir.exists() && !configDir.mkdir()) {
      throw new IllegalStateException("Unable to create working directory");
    }
    long ms = SystemClock.uptimeMillis();
    config = new LevelDB(new File(configDir, "db").getPath(), true, new LevelDB.ErrorHandler() {
      @Override public boolean onFatalError (LevelDB levelDB, Throwable error) {
        Tracer.onDatabaseError(error);
        return true;
      }

      @Override public void onError (LevelDB levelDB, String message, @Nullable Throwable error) {
        // Cannot use custom Log, since settings are not yet loaded
        android.util.Log.e(Log.LOG_TAG, message, error);
      }
    });
    int configVersion = 0;
    try {
      configVersion = Math.max(0, config.tryGetInt(KEY_VERSION));
    } catch (FileNotFoundException ignored) {
    }
    if (configVersion > VERSION) {
      Log.e("Downgrading database version: %d -> %d", configVersion, VERSION);
      config.putInt(KEY_VERSION, VERSION);
    }
    for (int version = configVersion + 1; version <= VERSION; version++) {
      SharedPreferences.Editor editor = config.edit();
      editor.putInt(KEY_VERSION, version);
      editor.apply();
    }
    Log.i("Opened database in %dms", SystemClock.uptimeMillis() - ms);
  }

  public static MoexConfig instance () {
    if (instance == null) {
      synchronized (MoexConfig.class) {
        if (instance == null) {
          if (hasInstance.getAndSet(true)) throw new AssertionError();
          instance = new MoexConfig();
        }
      }
    }
    return instance;
  }

  public LevelDB edit () {
    return config.edit();
  }

  public void remove (String key) {
    config.remove(key);
  }

  public void putLong (String key, long value) {
    config.putLong(key, value);
  }

  public long getLong (String key, long defValue) {
    return config.getLong(key, defValue);
  }

  public void putLongArray (String key, long[] value) {
    config.putLongArray(key, value);
  }

  public long[] getLongArray (String key) {
    return config.getLongArray(key);
  }

  public void putInt (String key, int value) {
    config.putInt(key, value);
  }

  public int getInt (String key, int defValue) {
    return config.getInt(key, defValue);
  }

  public void putFloat (String key, float value) {
    config.putFloat(key, value);
  }

  public void getFloat (String key, float defValue) {
    config.getFloat(key, defValue);
  }

  public void putBoolean (String key, boolean value) {
    config.putBoolean(key, value);
  }

  public boolean getBoolean (String key, boolean defValue) {
    return config.getBoolean(key, defValue);
  }

  public void putString (String key, @NonNull String value) {
    config.putString(key, value);
  }

  public String getString (String key, String defValue) {
    return config.getString(key, defValue);
  }

  public boolean containsKey (String key) {
    return config.contains(key);
  }

  public LevelDB config () {
    return config;
  }

  public interface SettingsChangeListener {
    void onSettingsChanged (String key, Object newSettings, Object oldSettings);
  }

  private ReferenceList<SettingsChangeListener> settingsListeners;

  public void addSettingsListener (SettingsChangeListener listener) {
    if (settingsListeners == null)
      settingsListeners = new ReferenceList<>();
    settingsListeners.add(listener);
  }

  public void removeSettingsListener (SettingsChangeListener listener) {
    if (settingsListeners != null) {
      settingsListeners.remove(listener);
    }
  }

  private void notifyClientListeners (String key, Object newSettings, Object oldSettings) {
    if (settingsListeners != null) {
      for (SettingsChangeListener listener : settingsListeners) {
        listener.onSettingsChanged(key, newSettings, oldSettings);
      }
    }
  }

  public void toggleDisableCameraButton () {
    putBoolean(KEY_DISABLE_CAMERA_BUTTON, disableCameraButton ^= true);
    notifyClientListeners(KEY_DISABLE_CAMERA_BUTTON, disableCameraButton, !disableCameraButton);
  }

  public void toggleDisableRecordButton () {
    putBoolean(KEY_DISABLE_RECORD_BUTTON, disableRecordButton ^= true);
    notifyClientListeners(KEY_DISABLE_RECORD_BUTTON, disableRecordButton, !disableRecordButton);
  }

  public void toggleDisableCommandsButton () {
    putBoolean(KEY_DISABLE_COMMANDS_BUTTON, disableCommandsButton ^= true);
    notifyClientListeners(KEY_DISABLE_COMMANDS_BUTTON, disableCommandsButton, !disableCommandsButton);
  }

  public void toggleDisableStickerTimestamp () {
    putBoolean(KEY_HIDE_STICKER_TIMESTAMP, hideStickerTimestamp ^= true);
    notifyClientListeners(KEY_HIDE_STICKER_TIMESTAMP, hideStickerTimestamp, !hideStickerTimestamp);
  }

  public void toggleAllowTestDcLogin () {
    putBoolean(KEY_ALLOW_TEST_DC_LOGIN, allowTestDcLogin ^= true);
  }

  public void toggleHidePhoneNumber () {
    putBoolean(KEY_HIDE_PHONE_NUMBER, hidePhoneNumber ^= true);
    notifyClientListeners(KEY_HIDE_PHONE_NUMBER, !hidePhoneNumber, hidePhoneNumber);
  }

  public void toggleDisableSendAsButton () {
    putBoolean(KEY_DISABLE_SEND_AS_BUTTON, disableSendAsButton ^= true);
    notifyClientListeners(KEY_DISABLE_SEND_AS_BUTTON, disableSendAsButton, !disableSendAsButton);
  }

  public void setStickerShape (int shape) {
    if (stickerShape != shape) {
      stickerShape = shape;
      remove(KEY_ROUNDED_STICKERS);
      putInt(KEY_STICKER_SHAPE, shape);
      notifyClientListeners(KEY_STICKER_SHAPE, null, null);
    }
  }

  public void setStickerSize (int size) {
    if (stickerSize != size) {
      stickerSize = size;
      if (size == STICKER_SIZE_DEFAULT) {
        remove(KEY_STICKER_SIZE);
      } else {
        putInt(KEY_STICKER_SIZE, size);
      }
      notifyClientListeners(KEY_STICKER_SIZE, null, null);
    }
  }

  public void setStickerTimePosition (int position) {
    if (stickerTimePosition != position) {
      stickerTimePosition = position;
      if (position == STICKER_TIME_OVERLAY) {
        remove(KEY_STICKER_TIME_POSITION);
      } else {
        putInt(KEY_STICKER_TIME_POSITION, position);
      }
      notifyClientListeners(KEY_STICKER_TIME_POSITION, null, null);
    }
  }

  public void toggleHideMessagesBadge () {
    putBoolean(KEY_HIDE_MESSAGES_BADGE, hideMessagesBadge ^= true);
  }

  public int getSizeLimit () {
    return getInt(KEY_CHANGE_SIZE_LIMIT, SIZE_LIMIT_1280);
  }

  public void setSizeLimit (int size) {
    if (size == SIZE_LIMIT_1280) {
      remove(KEY_CHANGE_SIZE_LIMIT);
    } else {
      putInt(KEY_CHANGE_SIZE_LIMIT, size);
    }
  }

  public void toggleRememberSendOptions () {
    putBoolean(KEY_REMEMBER_SEND_OPTIONS, rememberOptions ^= true);
  }

  public void SendAsCopy (boolean state) {
    putBoolean(KEY_REMEMBER_SEND_OPTIONS_AUTHOR, state);
  }

  public Boolean getAuthorState () {
    return getBoolean(KEY_REMEMBER_SEND_OPTIONS_AUTHOR, false);
  }

  public void SendWithoutCaption (boolean state) {
    putBoolean(KEY_REMEMBER_SEND_OPTIONS_CAPTIONS, state);
  }

  public Boolean getCaptionState () {
    return getBoolean(KEY_REMEMBER_SEND_OPTIONS_CAPTIONS, false);
  }

  public void SendSilent (boolean state) {
    putBoolean(KEY_REMEMBER_SEND_OPTIONS_SOUND, state);
  }

  public Boolean getSilentState () {
    return getBoolean(KEY_REMEMBER_SEND_OPTIONS_SOUND, false);
  }

  public void toggleSquareAvatar () {
    putBoolean(KEY_SQUARE_AVATAR, squareAvatar ^= true);
  }

  public void toggleBlurDrawer () {
    putBoolean(KEY_BLUR_DRAWER, blurDrawer ^= true);
    notifyClientListeners(KEY_BLUR_DRAWER, !blurDrawer, blurDrawer);
  }

  public int getHeaderText () {
    return getInt(KEY_CHANGE_HEADER_TEXT, HEADER_TEXT_MOEX);
  }

  public void setHeaderText (int mode) {
    int oldState = getHeaderText();
    if (mode == HEADER_TEXT_MOEX) {
      remove(KEY_CHANGE_HEADER_TEXT);
    } else {
      putInt(KEY_CHANGE_HEADER_TEXT, mode);
    }
    notifyClientListeners(KEY_CHANGE_HEADER_TEXT, mode, oldState);
  }

  public void toggleTypingInsteadChoosing () {
    putBoolean(KEY_TYPING_INSTEAD_CHOOSING, typingInsteadChoosing ^= true);
  }

  public void toggleDisableReactions () {
    putBoolean(KEY_DISABLE_REACTIONS, disableReactions ^= true);
  }

  public void setChannelBottomAction (int action) {
    if (channelBottomAction != action) {
      channelBottomAction = action;
      if (action == CHANNEL_BOTTOM_ACTION_DISCUSS) {
        remove(KEY_CHANNEL_BOTTOM_ACTION);
      } else {
        putInt(KEY_CHANNEL_BOTTOM_ACTION, action);
      }
      notifyClientListeners(KEY_CHANNEL_BOTTOM_ACTION, null, null);
    }
  }

  public void setChannelBottomBarMode (int mode) {
    if (channelBottomBarMode != mode) {
      channelBottomBarMode = mode;
      remove(KEY_HIDE_BOTTOM_BAR);
      if (mode == CHANNEL_BOTTOM_BAR_COLLAPSE) {
        remove(KEY_CHANNEL_BOTTOM_BAR_MODE);
      } else {
        putInt(KEY_CHANNEL_BOTTOM_BAR_MODE, mode);
      }
      notifyClientListeners(KEY_CHANNEL_BOTTOM_BAR_MODE, null, null);
    }
  }

  public void toggleDarkenDrawer () {
    putBoolean(KEY_DARKEN_DRAWER, darkenDrawer ^= true);
  }

  public void toggleSilentMessage () {
    putBoolean(KEY_SILENT_MESSAGE, silentMessage ^= true);
  }

  public void toggleQuickEdit () {
    putBoolean(KEY_CHAT_QUICK_EDIT, quickEdit ^= true);
  }

  public void toggleQuickFeatured () {
    putBoolean(KEY_CHAT_QUICK_FEATURED, quickFeatured ^= true);
  }

  public int getRoundVideos () {
    return getInt(KEY_ROUND_VIDEOS, Settings.instance().startRoundWithRear() ? START_WITH_REAR : START_WITH_FRONT);
  }

  public void setRoundVideos (int value) {
    putInt(KEY_ROUND_VIDEOS, value);
  }

  public void toggleDisableProxyOnVpn () {
    putBoolean(KEY_DISABLE_PROXY_ON_VPN, disableProxyOnVpn ^= true);
    notifyClientListeners(KEY_DISABLE_PROXY_ON_VPN, disableProxyOnVpn, !disableProxyOnVpn);
  }

  public static boolean shouldBypassProxyForVpn () {
    return disableProxyOnVpn && SystemUtils.isVpnActive();
  }

  /**
   * @return the user's background connection choice, or {@code null} until they pick one
   */
  public @Nullable Boolean getKeepAliveService () {
    return containsKey(KEY_KEEP_ALIVE_SERVICE) ? getBoolean(KEY_KEEP_ALIVE_SERVICE, false) : null;
  }

  public void setKeepAliveService (boolean enabled) {
    putBoolean(KEY_KEEP_ALIVE_SERVICE, enabled);
  }

  public boolean wasKeepAliveServiceStarted () {
    return getBoolean(KEY_KEEP_ALIVE_SERVICE_STARTED, false);
  }

  public void setKeepAliveServiceStarted (boolean started) {
    if (started) {
      putBoolean(KEY_KEEP_ALIVE_SERVICE_STARTED, true);
    } else {
      remove(KEY_KEEP_ALIVE_SERVICE_STARTED);
    }
  }

  public int getAutoPauseMediaTypes () {
    return getInt(KEY_AUTO_PAUSE_MEDIA_TYPES, 0);
  }

  public void setAutoPauseMediaTypes (int flags) {
    putInt(KEY_AUTO_PAUSE_MEDIA_TYPES, flags);
  }

  public static boolean shouldAutoPauseFor (int mediaType) {
    return (instance().getAutoPauseMediaTypes() & mediaType) != 0;
  }

  public void setAutoPauseResumeSystemPlayback (boolean value) {
    autoPauseResumeSystemPlayback = value;
    putBoolean(KEY_AUTO_PAUSE_RESUME, value);
  }

  public void toggleHeaderAvatar () {
    putBoolean(KEY_HEADER_AVATAR, headerAvatar ^= true);
    notifyClientListeners(KEY_HEADER_AVATAR, headerAvatar, !headerAvatar);
  }

  public void toggleCrashReports () {
    putBoolean(KEY_CRASH_REPORTS, crashReports ^= true);
    if (crashReports) {
      FirebaseCrashlytics.getInstance().deleteUnsentReports();
    }
    FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(crashReports);
  }

  public static boolean isDrawerItemVisible (int item) {
    return item == DRAWER_ITEM_SETTINGS || (drawerItems & item) != 0;
  }

  public int[] getDrawerOrder () {
    int[] order = config.getIntArray(KEY_DRAWER_ORDER);
    return order != null ? mergeDrawerOrder(order, DRAWER_ORDER_DEFAULT) : DRAWER_ORDER_DEFAULT.clone();
  }

  public void setDrawerOrder (int[] order) {
    int[] newOrder = mergeDrawerOrder(order, getDrawerOrder());
    if (Arrays.equals(newOrder, DRAWER_ORDER_DEFAULT)) {
      remove(KEY_DRAWER_ORDER);
    } else {
      config.putIntArray(KEY_DRAWER_ORDER, newOrder);
    }
    notifyClientListeners(KEY_DRAWER_ORDER, newOrder, null);
  }

  private static int[] mergeDrawerOrder (int[] order, int[] reference) {
    List<Integer> referenceItems = new ArrayList<>(reference.length);
    for (int item : reference) {
      referenceItems.add(item);
    }
    List<Integer> items = new ArrayList<>(reference.length);
    for (int item : order) {
      if (referenceItems.contains(item) && !items.contains(item)) {
        items.add(item);
      }
    }
    for (int i = 0; i < reference.length; i++) {
      if (!items.contains(reference[i])) {
        items.add(Math.min(i, items.size()), reference[i]);
      }
    }
    int[] result = new int[items.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = items.get(i);
    }
    return result;
  }

  public void toggleDrawerItem (int item) {
    int oldItems = drawerItems;
    drawerItems ^= item;
    if (drawerItems == DRAWER_ITEMS_DEFAULT) {
      remove(KEY_DRAWER_ITEMS);
    } else {
      putInt(KEY_DRAWER_ITEMS, drawerItems);
    }
    notifyClientListeners(KEY_DRAWER_ITEMS, drawerItems, oldItems);
  }
}
