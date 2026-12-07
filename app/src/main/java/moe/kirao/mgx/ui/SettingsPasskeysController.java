package moe.kirao.mgx.ui;

import android.content.Context;
import android.os.Build;
import android.view.View;
import android.widget.Toast;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import me.vkryl.android.SdkVersion;
import me.vkryl.core.StringUtils;
import moe.kirao.mgx.utils.PasskeyUtils;
import tgx.flavor.PasskeyCredentials;

public class SettingsPasskeysController extends RecyclerViewController<TdApi.Passkey[]> implements View.OnClickListener {
  public SettingsPasskeysController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override public int getId () {
    return R.id.controller_passkeys;
  }

  @Override public CharSequence getName () {
    return Lang.getString(R.string.Passkeys);
  }

  private SettingsAdapter adapter;
  private final List<TdApi.Passkey> passkeys = new ArrayList<>();
  private boolean isCreating;

  @Override protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    passkeys.addAll(Arrays.asList(getArgumentsStrict()));

    adapter = new SettingsAdapter(this) {
      @Override protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (item.getId() == R.id.btn_passkey) {
          TdApi.Passkey passkey = (TdApi.Passkey) item.getData();
          view.setCustomEmoji(passkey.softwareIconCustomEmojiId);
          view.setData(passkey.lastUsageDate != 0 ?
            Lang.getString(R.string.PasskeyLastUsedOn, Lang.getDate(passkey.lastUsageDate, TimeUnit.SECONDS)) :
            Lang.getString(R.string.PasskeyCreatedOn, Lang.getDate(passkey.additionDate, TimeUnit.SECONDS)));
        } else if (item.getId() == R.id.btn_passkeyAdd) {
          view.setEnabledAnimated(!isCreating, isUpdate);
        }
      }
    };
    adapter.setItems(buildItems(), false);
    recyclerView.setAdapter(adapter);
  }

  private List<ListItem> buildItems () {
    boolean isSupported = PasskeyUtils.isSupported(context);
    boolean canAdd = isSupported && passkeys.size() < tdlib.options().loginPasskeyCountMax;
    List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    if (canAdd || !passkeys.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      for (TdApi.Passkey passkey : passkeys) {
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_passkey, R.drawable.baseline_vpn_key_24,
          StringUtils.isEmpty(passkey.name) ? Lang.getString(R.string.PasskeyUnknown) : passkey.name).setData(passkey));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      if (canAdd) {
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_passkeyAdd, R.drawable.baseline_add_24, R.string.Add));
      } else {
        items.remove(items.size() - 1);
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    CharSequence info;
    if (canAdd) {
      info = Lang.getString(R.string.PasskeyInfo);
    } else if (isSupported) {
      info = Lang.getString(R.string.PasskeyLimitReached);
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      info = Lang.getString(R.string.AndroidVersionWarning, SdkVersion.getPrettyName(Build.VERSION_CODES.UPSIDE_DOWN_CAKE), Build.VERSION_CODES.UPSIDE_DOWN_CAKE);
    } else {
      info = Lang.getMarkdownString(this, R.string.PasskeyUnsupportedInfo);
    }
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, info, false));
    if (isSupported) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_passkeySettings, R.drawable.baseline_settings_24, R.string.Settings));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.PasskeyUnsupportedInfo), false));
    }
    return items;
  }

  @Override public void onClick (View v) {
    final int id = v.getId();
    if (id == R.id.btn_passkeyAdd) {
      if (isCreating || !PasskeyUtils.isSupported(context)) {
        return;
      }
      isCreating = true;
      adapter.updateValuedSettingById(R.id.btn_passkeyAdd);
      PasskeyUtils.create(this, passkey -> {
        isCreating = false;
        if (passkey != null) {
          passkeys.add(0, passkey);
          adapter.setItems(buildItems(), false);
          UI.showToast(R.string.PasskeyAdded, Toast.LENGTH_SHORT);
        } else {
          adapter.updateValuedSettingById(R.id.btn_passkeyAdd);
        }
      });
    } else if (id == R.id.btn_passkey) {
      TdApi.Passkey passkey = (TdApi.Passkey) ((ListItem) v.getTag()).getData();
      showConfirm(Strings.getTitleAndText(Lang.getString(R.string.PasskeyDeleteTitle), Lang.getString(R.string.PasskeyDeleteText)),
        Lang.getString(R.string.Delete), R.drawable.baseline_delete_forever_24, OptionColor.RED, () -> removePasskey(passkey));
    } else if (id == R.id.btn_passkeySettings) {
      PasskeyCredentials.openSettings(context);
    }
  }

  private void removePasskey (TdApi.Passkey passkey) {
    tdlib.send(new TdApi.RemoveLoginPasskey(passkey.id), ok -> runOnUiThreadOptional(() -> {
      passkeys.remove(passkey);
      adapter.setItems(buildItems(), false);
    }), error -> runOnUiThreadOptional(() -> UI.showError(error)));
  }
}
