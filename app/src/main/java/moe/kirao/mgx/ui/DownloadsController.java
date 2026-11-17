/*
 * This file is created under moeGramX project development under GPLv3 license.
 * Copyright © Kira Roubin (jplie), 2026 (kira@kirao.cat)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 */
package moe.kirao.mgx.ui;

import android.content.Context;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.collection.SparseArrayCompat;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.InlineResult;
import org.thunderdog.challegram.data.InlineResultCommon;
import org.thunderdog.challegram.telegram.DownloadsListUpdateListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.ScalableTextView;

import java.util.ArrayList;
import java.util.Collections;

import me.vkryl.core.StringUtils;
import tgx.td.Td;

public class DownloadsController extends RecyclerViewController<Void> implements View.OnClickListener, View.OnLongClickListener, DownloadsListUpdateListener {
  private static final int PAGE_SIZE = 100;
  private static final int ACTIVE_HEADER_POSITION = 1;

  private final ArrayList<TdApi.FileDownload> active = new ArrayList<>();
  private final ArrayList<TdApi.FileDownload> completed = new ArrayList<>();
  private final SparseArrayCompat<InlineResult<?>> results = new SparseArrayCompat<>();

  private SettingsAdapter adapter;
  private boolean isLoaded;

  public DownloadsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_downloads;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.Downloads);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setButtonText (ListItem item, ScalableTextView view, boolean isUpdate) {
        CharSequence text = Lang.uppercase(Lang.getString(item.getIntValue()));
        if (isUpdate) {
          view.replaceText(text);
        } else {
          Views.setMediumText(view, text);
        }
      }
    };
    buildCells();
    recyclerView.setAdapter(adapter);
    tdlib.listeners().subscribeToDownloadsListUpdates(this);
    load("");
  }

  @Override
  public void destroy () {
    super.destroy();
    tdlib.listeners().unsubscribeFromDownloadsListUpdates(this);
  }

  private void load (String offset) {
    tdlib.send(new TdApi.SearchFileDownloads("", false, false, offset, PAGE_SIZE), (found, error) -> runOnUiThreadOptional(() -> {
      if (found != null) {
        for (TdApi.FileDownload download : found.files) {
          addDownload(download, false);
        }
        if (found.files.length > 0 && !StringUtils.isEmpty(found.nextOffset)) {
          load(found.nextOffset);
          return;
        }
      }
      Collections.sort(completed, (a, b) -> Integer.compare(b.completeDate, a.completeDate));
      isLoaded = true;
      buildCells();
    }));
  }

  private void addDownload (TdApi.FileDownload download, boolean atTop) {
    if (download.message == null) {
      removeDownload(download.fileId);
      return;
    }
    InlineResult<?> result;
    if (download.message.content.getConstructor() == TdApi.MessageVideo.CONSTRUCTOR) {
      TdApi.Video video = ((TdApi.MessageVideo) download.message.content).video;
      TdApi.Document document = new TdApi.Document(StringUtils.isEmpty(video.fileName) ? Lang.getString(R.string.Video) : video.fileName, video.mimeType, video.minithumbnail, video.thumbnail, video.video);
      result = new InlineResultCommon(context, tdlib, download.message, document).setMessage(download.message);
    } else {
      result = InlineResult.valueOf(context, tdlib, download.message);
      if (result instanceof InlineResultCommon && Td.isAudio(download.message.content)) {
        ((InlineResultCommon) result).setIsTrack(false);
      }
    }
    if (result == null) {
      removeDownload(download.fileId);
      return;
    }
    ArrayList<TdApi.FileDownload> list = download.completeDate != 0 ? completed : active;
    TdApi.FileDownload previous = findDownload(download.fileId);
    int previousIndex = list.indexOf(previous);
    if (previousIndex != -1) {
      list.set(previousIndex, download);
      results.put(download.fileId, result);
      if (isLoaded) {
        int position = adapter.indexOfViewByIdAndValue(R.id.btn_file, download.fileId);
        adapter.setItem(position, newDownloadItem(download));
        updatePauseAllButton();
      }
      return;
    }
    if (previous != null) {
      removeDownload(download.fileId);
    }
    results.put(download.fileId, result);
    if (atTop) {
      list.add(0, download);
    } else {
      list.add(download);
    }
    if (isLoaded) {
      if (results.size() == 1) {
        adapter.removeItem(adapter.getItemCount() - 1);
      }
      ListItem item = newDownloadItem(download);
      if (list == active && active.size() == 1) {
        adapter.addItems(ACTIVE_HEADER_POSITION, newSectionHeader(false), new ListItem(ListItem.TYPE_SHADOW_TOP), item, new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      } else {
        int header = list == active ? ACTIVE_HEADER_POSITION : adapter.indexOfViewById(R.id.btn_clearRecentDownloads);
        adapter.addItem(header + 2, item);
      }
      updatePauseAllButton();
    }
  }

  private void removeDownload (int fileId) {
    TdApi.FileDownload download = findDownload(fileId);
    if (download == null) return;
    ArrayList<TdApi.FileDownload> list = download.completeDate != 0 ? completed : active;
    list.remove(download);
    results.remove(fileId);
    if (isLoaded) {
      if (list == active && active.isEmpty()) {
        adapter.removeRange(ACTIVE_HEADER_POSITION, 4);
      } else {
        adapter.removeItem(adapter.indexOfViewByIdAndValue(R.id.btn_file, fileId));
      }
      if (results.size() == 0) {
        adapter.addItem(adapter.getItemCount(), newEmptyItem());
      }
      updatePauseAllButton();
    }
  }

  private @Nullable TdApi.FileDownload findDownload (int fileId) {
    for (TdApi.FileDownload download : active) {
      if (download.fileId == fileId) {
        return download;
      }
    }
    for (TdApi.FileDownload download : completed) {
      if (download.fileId == fileId) {
        return download;
      }
    }
    return null;
  }

  private boolean hasRunningDownloads () {
    for (TdApi.FileDownload download : active) {
      if (!download.isPaused) {
        return true;
      }
    }
    return false;
  }

  private void buildCells () {
    ArrayList<ListItem> items = new ArrayList<>();
    if (!isLoaded) {
      items.add(new ListItem(ListItem.TYPE_PROGRESS));
    } else {
      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
      if (!active.isEmpty()) {
        addSection(items, active, false);
      }
      addSection(items, completed, true);
      if (results.size() == 0) {
        items.add(newEmptyItem());
      }
    }
    adapter.setItems(items, false);
  }

  private ListItem newDownloadItem (TdApi.FileDownload download) {
    return new ListItem(ListItem.TYPE_CUSTOM_INLINE, R.id.btn_file).setIntValue(download.fileId).setData(results.get(download.fileId));
  }

  private ListItem newEmptyItem () {
    return new ListItem(ListItem.TYPE_EMPTY, 0, 0, R.string.NoDownloadFilesFound);
  }

  private ListItem newSectionHeader (boolean isCompleted) {
    return isCompleted
      ? new ListItem(ListItem.TYPE_HEADER_WITH_TEXT_BUTTON, R.id.btn_clearRecentDownloads, 0, R.string.RecentlyDownloaded).setIntValue(R.string.Clear)
      : new ListItem(ListItem.TYPE_HEADER_WITH_TEXT_BUTTON, R.id.btn_pauseAllDownloads, 0, R.string.DownloadsActive).setIntValue(hasRunningDownloads() ? R.string.PauseAll : R.string.ResumeAll);
  }

  private void addSection (ArrayList<ListItem> items, ArrayList<TdApi.FileDownload> downloads, boolean isCompleted) {
    items.add(newSectionHeader(isCompleted));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    for (TdApi.FileDownload download : downloads) {
      items.add(newDownloadItem(download));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
  }

  private void updatePauseAllButton () {
    if (active.isEmpty()) {
      return;
    }
    ListItem header = adapter.getItem(ACTIVE_HEADER_POSITION);
    int buttonRes = hasRunningDownloads() ? R.string.PauseAll : R.string.ResumeAll;
    if (header != null && header.getIntValue() != buttonRes) {
      header.setIntValue(buttonRes);
      adapter.updateValuedSettingByPosition(ACTIVE_HEADER_POSITION);
    }
  }

  @Override
  public void onClick (View v) {
    if (v.getId() == R.id.btn_pauseAllDownloads) {
      if (hasRunningDownloads()) {
        for (TdApi.FileDownload download : active) {
          if (!download.isPaused) {
            tdlib.files().pauseDownloadByUser(download.fileId);
          }
        }
        tdlib.client().send(new TdApi.ToggleAllDownloadsArePaused(true), tdlib.silentHandler());
      } else {
        for (TdApi.FileDownload download : active) {
          if (download.isPaused) {
            tdlib.files().resumeDownloadByUser(download.fileId);
          }
        }
        tdlib.client().send(new TdApi.ToggleAllDownloadsArePaused(false), tdlib.silentHandler());
      }
    } else if (v.getId() == R.id.btn_clearRecentDownloads) {
      if (completed.isEmpty()) {
        return;
      }
      showOptions(null, new int[] {R.id.btn_clearRecentDownloads, R.id.btn_cancel}, new String[] {Lang.getString(R.string.ClearDownloadsList), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_clear_all_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_clearRecentDownloads) {
          tdlib.client().send(new TdApi.RemoveAllFilesFromDownloads(false, true, false), tdlib.silentHandler());
        }
        return true;
      });
    } else if (v.getId() == R.id.btn_file) {
      ListItem item = (ListItem) v.getTag();
      TdApi.FileDownload download = findDownload(item.getIntValue());
      InlineResult<?> result = results.get(item.getIntValue());
      if (download == null || result == null) {
        return;
      }
      if (download.completeDate == 0) {
        if (download.isPaused) {
          tdlib.files().resumeDownloadByUser(download.fileId);
        } else {
          tdlib.files().pauseDownloadByUser(download.fileId);
        }
      } else if (result.getType() == InlineResult.TYPE_AUDIO) {
        tdlib.context().player().playPauseMessage(tdlib, result.getMessage(), null);
      } else {
        ((InlineResultCommon) result).performClick(v);
      }
    }
  }

  @Override
  public boolean onLongClick (View v) {
    if (v.getId() != R.id.btn_file) {
      return false;
    }
    ListItem item = (ListItem) v.getTag();
    TdApi.FileDownload download = findDownload(item.getIntValue());
    if (download == null) {
      return false;
    }
    showOptions(null,
      new int[] {R.id.btn_showInChat, R.id.btn_removeFromDownloads, R.id.btn_deleteFile},
      new String[] {Lang.getString(R.string.ShowInChat), Lang.getString(R.string.RemoveFromDownloads), Lang.getString(R.string.DeleteFromCache)},
      new int[] {OptionColor.NORMAL, OptionColor.NORMAL, OptionColor.RED},
      new int[] {R.drawable.baseline_visibility_24, R.drawable.baseline_remove_circle_24, R.drawable.baseline_delete_24},
      (itemView, id) -> {
        if (id == R.id.btn_showInChat) {
          tdlib.ui().openMessage(this, download.message, new TdlibUi.UrlOpenParameters().tooltip(context().tooltipManager().builder(v)));
        } else if (id == R.id.btn_removeFromDownloads || id == R.id.btn_deleteFile) {
          if (download.completeDate == 0 && !download.isPaused) {
            tdlib.files().pauseDownloadByUser(download.fileId);
          }
          if (id == R.id.btn_deleteFile) {
            tdlib.context().player().stopPlaybackIfPlaying(download.fileId);
          }
          tdlib.client().send(new TdApi.RemoveFileFromDownloads(download.fileId, id == R.id.btn_deleteFile), tdlib.silentHandler());
        }
        return true;
      });
    return true;
  }

  @Override
  public void updateFileAddedToDownloads (TdApi.FileDownload fileDownload, TdApi.DownloadedFileCounts counts) {
    runOnUiThreadOptional(() -> addDownload(fileDownload, true));
  }

  @Override
  public void updateFileDownload (int fileId, int completeDate, boolean isPaused, TdApi.DownloadedFileCounts counts) {
    runOnUiThreadOptional(() -> {
      TdApi.FileDownload download = findDownload(fileId);
      if (download == null) {
        return;
      }
      boolean completedNow = download.completeDate == 0 && completeDate != 0;
      boolean pauseChanged = download.isPaused != isPaused;
      if (completedNow) {
        active.remove(download);
        completed.add(0, download);
      }
      download.completeDate = completeDate;
      download.isPaused = isPaused;
      if (!isLoaded) {
        return;
      }
      if (completedNow) {
        int position = adapter.indexOfViewByIdAndValue(R.id.btn_file, fileId);
        int completedHeader = adapter.indexOfViewById(R.id.btn_clearRecentDownloads);
        adapter.moveItem(position, completedHeader + 1);
        if (active.isEmpty()) {
          adapter.removeRange(ACTIVE_HEADER_POSITION, 3);
        }
      }
      if (completedNow || (completeDate == 0 && pauseChanged)) {
        updatePauseAllButton();
      }
    });
  }

  @Override
  public void updateFileRemovedFromDownloads (int fileId, TdApi.DownloadedFileCounts counts) {
    runOnUiThreadOptional(() -> removeDownload(fileId));
  }
}
