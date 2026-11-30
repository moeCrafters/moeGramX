package moe.kirao.mgx.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.component.user.RemoveHelper;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ActivityResultHandler;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import moe.kirao.mgx.plugins.PluginManager;

public class PluginsController extends RecyclerViewController<Void> implements View.OnClickListener, ActivityResultHandler {
  private static final int REQUEST_INSTALL_PLUGIN = 9181;
  private static final int PLUGIN_ID_OFFSET = 100000;

  public PluginsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override public int getId () {
    return R.id.controller_plugins;
  }

  @Override public CharSequence getName () {
    return Lang.getString(R.string.MoexPlugins);
  }

  private SettingsAdapter adapter;
  private final List<PluginManager.InstalledPlugin> shownPlugins = new ArrayList<>();

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @SuppressLint("ResourceType")
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        view.setDrawModifier(item.getDrawModifier());
        view.setIconColorId(ColorId.NONE); // reset
        PluginManager.InstalledPlugin plugin = pluginForViewId(item.getId());
        if (item.getId() == R.id.btn_safeModeStart) {
          view.setIconColorId(ColorId.nameYellow);
          view.setData(R.string.MoexSafeModeRecovery);
        } else if (plugin != null && item.getId() % 2 == 1) {
          view.setIconColorId(ColorId.textNegative); // red error
        } else if (plugin != null && item.getId() % 2 == 0) {
          view.getToggler().setRadioEnabled(plugin.enabled, isUpdate);
        }
      }
    };
    rebuildItems();
    recyclerView.setAdapter(adapter);

    attachSwipeToDelete(recyclerView);
  }

  private androidx.recyclerview.widget.ItemTouchHelper swipeHelper;

  private void attachSwipeToDelete (CustomRecyclerView recyclerView) {
    swipeHelper = new ItemTouchHelper(new ItemTouchHelper.Callback() {
      @Override
      public int getMovementFlags (RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder) {
        if (viewHolder.getItemViewType() != ListItem.TYPE_RADIO_SETTING || pluginForViewId(viewHolder.itemView.getId()) == null) {
          return 0;
        }
        return makeMovementFlags(0, ItemTouchHelper.LEFT);
      }

      @Override
      public boolean isItemViewSwipeEnabled () {
        return true;
      }

      @Override
      public boolean isLongPressDragEnabled () {
        return false;
      }

      @Override
      public boolean onMove (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
        return false;
      }

      @Override
      public void onChildDraw (@NonNull Canvas c, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, float dX, float dY, int actionState, boolean isCurrentlyActive) {
        if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && viewHolder.itemView instanceof RemoveHelper.RemoveDelegate) {
          ((RemoveHelper.RemoveDelegate) viewHolder.itemView).setRemoveDx(dX);
        } else {
          super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
        }
      }

      @Override
      public void clearView (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
        super.clearView(recyclerView, viewHolder);
        if (viewHolder.itemView instanceof SettingView) {
          ((SettingView) viewHolder.itemView).resetRemoveSwipe();
        }
      }

      @Override
      public void onSwiped (RecyclerView.ViewHolder viewHolder, int direction) {
        if (direction != ItemTouchHelper.LEFT) {
          return;
        }
        swipeHelper.onChildViewDetachedFromWindow(viewHolder.itemView);
        PluginManager.InstalledPlugin plugin = pluginForViewId(viewHolder.itemView.getId());
        if (plugin == null) {
          return;
        }
        if (viewHolder.itemView instanceof RemoveHelper.RemoveDelegate) {
          ((RemoveHelper.RemoveDelegate) viewHolder.itemView).setRemoveDx(0);
        }
        confirmUninstall(plugin, viewHolder);
      }
    });
    swipeHelper.attachToRecyclerView(recyclerView);
  }

  private void confirmUninstall (PluginManager.InstalledPlugin plugin, RecyclerView.ViewHolder viewHolder) {
    showOptions(
      null,
      new int[]{R.id.btn_delete, R.id.btn_cancel},
      new String[]{Lang.getString(R.string.MoexPluginsUninstall), Lang.getString(R.string.Cancel)},
      new int[]{ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL},
      new int[]{R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24},
      (_, id) -> {
        if (id == R.id.btn_delete) {
          PluginManager.instance().uninstall(plugin.id);
          rebuildItems();
        } else {
          if (viewHolder.itemView instanceof SettingView) {
            ((SettingView) viewHolder.itemView).resetRemoveSwipe();
          }
          adapter.notifyDataSetChanged();
          adapter.updateAllValuedSettings();
        }
        return true;
      }
    );
  }

  private PluginManager.InstalledPlugin pluginForViewId (int viewId) {
    if (viewId < PLUGIN_ID_OFFSET) {
      return null;
    }
    int index = (viewId - PLUGIN_ID_OFFSET) / 2;
    return index >= 0 && index < shownPlugins.size() ? shownPlugins.get(index) : null;
  }

  // odd ids are "show error" rows derived from the even toggle id
  private static int errorViewIdFor (int toggleViewId) {
    return toggleViewId + 1;
  }

  private void rebuildItems () {
    List<PluginManager.InstalledPlugin> plugins = PluginManager.instance().getPlugins();
    ArrayList<ListItem> items = new ArrayList<>();

    if (PluginManager.instance().isSafeMode()) {
      items.add(new ListItem(ListItem.TYPE_INFO_SETTING, R.id.btn_safeModeStart, R.drawable.baseline_warning_24, Lang.getString(R.string.MoexSafeModeRecoveryHint)).setTextColorId(ColorId.nameYellow));
    }

    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.MoexPluginsDisclaimer));
    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexPluginsInstalled));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    shownPlugins.clear();
    int viewId = PLUGIN_ID_OFFSET;
    for (int i = 0; i < plugins.size(); i++) {
      PluginManager.InstalledPlugin plugin = plugins.get(i);
      shownPlugins.add(plugin);
      items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, viewId, 0, plugin.name));
      if (plugin.error != null) {
        items.add(new ListItem(ListItem.TYPE_SETTING, errorViewIdFor(viewId), R.drawable.baseline_warning_24, Lang.getString(R.string.MoexPluginsShowError)).setTextColorId(ColorId.textNegative));
      }
      if (i < plugins.size() - 1) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      viewId += 2;
    }
    if (plugins.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.MoexPluginsEmpty));
    }
    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexPluginsActions));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_installPlugin, R.drawable.baseline_extension_24, R.string.MoexPluginsInstall));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

    if (adapter != null) {
      adapter.setItems(items, false);
      adapter.updateAllValuedSettings();
      adapter.notifyDataSetChanged();
    } else {
      adapter.setItems(items, false);
    }
  }

  @Override
  public void onClick (View v) {
    int viewId = v.getId();
    if (viewId == R.id.btn_installPlugin) {
      installFromFileDialog();
    } else if (viewId == R.id.btn_safeModeStart) {
      PluginManager.instance().exitSafeMode();
      rebuildItems();
      UI.showToast(R.string.Done, android.widget.Toast.LENGTH_SHORT);
    } else if (viewId >= PLUGIN_ID_OFFSET) {
      PluginManager.InstalledPlugin plugin = pluginForViewId(viewId);
      if (plugin != null) {
        if (viewId % 2 == 1) {
          showOptions(
            plugin.error.strip(),
            new int[]{R.id.menu_btn_copy},
            new String[]{Lang.getString(R.string.Copy)},
            new int[]{ViewController.OptionColor.NORMAL},
            new int[]{R.drawable.baseline_content_copy_24},
            (_, id) -> {
              if (id == R.id.menu_btn_copy) {
                U.copyText(plugin.error);
              }
              return true;
            }
          );
        } else {
          if (plugin.enabled && plugin.error != null) {
            PluginManager.instance().restart(plugin.id);
            UI.showToast(R.string.MoexPluginsRestartHint, android.widget.Toast.LENGTH_SHORT);
          } else {
            PluginManager.instance().setEnabled(plugin.id, !plugin.enabled);
          }
          adapter.updateValuedSettingById(viewId);
        }
      }
    }
  }

  @Override
  public void onFocus () {
    super.onFocus();
    rebuildItems();
  }

  private void installFromFileDialog () {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("*/*");
    intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/javascript", "application/javascript", "application/x-javascript"});
    UI.getContext(context).startActivityForResult(intent, REQUEST_INSTALL_PLUGIN);
  }

  private String resolveDisplayName (Uri uri) {
    try (android.database.Cursor cursor = context.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      if (cursor != null && cursor.moveToFirst()) {
        return cursor.getString(0);
      }
    } catch (Throwable ignored) { }
    return null;
  }

  @Override
  public void onActivityResult (int requestCode, int resultCode, Intent data) {
    if (requestCode != REQUEST_INSTALL_PLUGIN || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
      return;
    }
    Uri uri = data.getData();
    try {
      String name = resolveDisplayName(uri);
      if (name == null || name.isEmpty()) {
        name = U.getFileName(uri.toString());
        if (name.isEmpty()) {
          name = "plugin.js";
        }
      }
      if (!name.endsWith(".js")) {
        name += ".js";
      }
      InputStream in = context.getContentResolver().openInputStream(uri);
      if (in != null) {
        PluginManager.instance().install(name, in);
        in.close();
      }
      rebuildItems();
      UI.showToast(R.string.Done, android.widget.Toast.LENGTH_SHORT);
    } catch (Throwable t) {
      UI.showToast("Failed: " + t.getMessage(), android.widget.Toast.LENGTH_SHORT);
    }
  }
}
