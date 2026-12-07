package moe.kirao.mgx.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.BuildConfig;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.component.user.RemoveHelper;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingHolder;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.SliderWrapView;

import java.util.ArrayList;

import me.vkryl.core.collection.IntList;
import moe.kirao.mgx.MoexConfig;
import moe.kirao.mgx.widget.StickerChatPreviewView;

public class SettingsMoexController extends RecyclerViewController<SettingsMoexController.Args> implements View.OnClickListener, View.OnLongClickListener {
  public SettingsMoexController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override public int getId () {
    return R.id.controller_moexSettings;
  }

  public static final int CATEGORY_GENERAL = 1;
  public static final int CATEGORY_INTERFACE = 2;
  public static final int CATEGORY_CHATS = 3;
  public static final int CATEGORY_MISC = 4;
  public static final int CATEGORY_DRAWER = 5;

  private int category;

  public static class Args {
    private final int category;

    public Args (int category) {
      this.category = category;
    }
  }

  @Override
  public void setArguments (Args args) {
    super.setArguments(args);
    this.category = args.category;
  }

  @Override public CharSequence getName () {
    return category == CATEGORY_GENERAL
      ? Lang.getString(R.string.GeneralMoexSettings) : category == CATEGORY_CHATS
      ? Lang.getString(R.string.Chats) : category == CATEGORY_INTERFACE
      ? Lang.getString(R.string.InterfaceMoexSettings) : category == CATEGORY_MISC
      ? Lang.getString(R.string.Other) : category == CATEGORY_DRAWER
      ? Lang.getString(R.string.DrawerItems) : Lang.getString(R.string.MoexSettings);
  }

  private SettingsAdapter adapter;
  private StickerChatPreviewView stickerPreview;
  private ItemTouchHelper drawerTouchHelper;

  @Override public void onClick (View v) {
    int viewId = v.getId();
    SettingsMoexController c = new SettingsMoexController(context, tdlib);

    if (viewId == R.id.btn_GeneralMoexSettings) {
      c.setArguments(new SettingsMoexController.Args(SettingsMoexController.CATEGORY_GENERAL));
      navigateTo(c);
    } else if (viewId == R.id.btn_InterfaceMoexSettings) {
      c.setArguments(new SettingsMoexController.Args(SettingsMoexController.CATEGORY_INTERFACE));
      navigateTo(c);
    } else if (viewId == R.id.btn_ChatsMoexSettings) {
      c.setArguments(new SettingsMoexController.Args(SettingsMoexController.CATEGORY_CHATS));
      navigateTo(c);
    } else if (viewId == R.id.btn_MiscMoexSettings) {
      c.setArguments(new SettingsMoexController.Args(SettingsMoexController.CATEGORY_MISC));
      navigateTo(c);
    } else if (viewId == R.id.btn_moexCrowdinLink) {
      tdlib.ui().openUrl(this, Lang.getString(R.string.MoexCrowdinLink), new TdlibUi.UrlOpenParameters());
    } else if (viewId == R.id.btn_moexChatLink) {
      tdlib.ui().openUrl(this, Lang.getString(R.string.MoexChatLink), new TdlibUi.UrlOpenParameters().forceInstantView());
    } else if (viewId == R.id.btn_moexChannelLink) {
      tdlib.ui().openUrl(this, Lang.getString(R.string.MoexChannelLink), new TdlibUi.UrlOpenParameters().forceInstantView());
    } else if (viewId == R.id.btn_moexSourceLink) {
      tdlib.ui().openUrl(this, Lang.getString(R.string.MoexSourceLink), new TdlibUi.UrlOpenParameters());
    } else if (viewId == R.id.btn_build) {
      UI.showToast(R.string.cuteToast, Toast.LENGTH_SHORT);
    } else if (viewId == R.id.btn_hidePhone) {
      MoexConfig.instance().toggleHidePhoneNumber();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_allowTestDcLogin) {
      MoexConfig.instance().toggleAllowTestDcLogin();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_showIdProfile) {
      Settings.instance().setExperimentEnabled(Settings.EXPERIMENT_FLAG_SHOW_PEER_IDS, adapter.toggleView(v));
    } else if (viewId == R.id.btn_hideMessagesBadge) {
      MoexConfig.instance().toggleHideMessagesBadge();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_changeSizeLimit) {
      showChangeSizeLimit();
    } else if (viewId == R.id.btn_squareAvatar) {
      MoexConfig.instance().toggleSquareAvatar();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_blurDrawer) {
      MoexConfig.instance().toggleBlurDrawer();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_autoPauseMedia) {
      showAutoPauseTypeOptions();
    } else if (viewId == R.id.btn_headerText) {
      showHeaderTextOptions();
    } else if (viewId == R.id.btn_disableReactions) {
      MoexConfig.instance().toggleDisableReactions();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_hideMessagePanelButtons) {
      showHideMessagePanelOptions();
    } else if (viewId == R.id.btn_channelBottomBar) {
      showChannelBottomBarOptions();
    } else if (viewId == R.id.btn_stickerShape) {
      showStickerShapeOptions();
    } else if (viewId == R.id.btn_stickerTimePosition) {
      showStickerTimePositionOptions();
    } else if (viewId == R.id.btn_rememberOptions) {
      MoexConfig.instance().toggleRememberSendOptions();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_typingInstead) {
      MoexConfig.instance().toggleTypingInsteadChoosing();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_darkenDrawer) {
      MoexConfig.instance().toggleDarkenDrawer();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_drawerItems) {
      c.setArguments(new SettingsMoexController.Args(SettingsMoexController.CATEGORY_DRAWER));
      navigateTo(c);
    } else if (viewId == R.id.btn_drawerItem || viewId == R.id.btn_night) {
      ListItem item = (ListItem) v.getTag();
      if (item.getLongId() == MoexConfig.DRAWER_ITEM_SETTINGS) {
        context().tooltipManager().builder(v).controller(this).show(tdlib, Lang.getString(R.string.DrawerSettingsLocked)).hideDelayed();
      } else {
        MoexConfig.instance().toggleDrawerItem((int) item.getLongId());
        adapter.updateValuedSetting(item);
      }
    } else if (viewId == R.id.btn_silent) {
      MoexConfig.instance().toggleSilentMessage();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_rearRounds) {
      showRoundVideoCameraOptions();
    } else if (viewId == R.id.btn_toggleEdgeAnimSide) {
      handleSettingClick(v, adapter);
    } else if (viewId == R.id.btn_headerAvatar) {
      MoexConfig.instance().toggleHeaderAvatar();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_crashReports) {
      MoexConfig.instance().toggleCrashReports();
      adapter.updateValuedSettingById(viewId);
    } else if (viewId == R.id.btn_plugins) {
      PluginsController plugins = new PluginsController(context, tdlib);
      navigateTo(plugins);
    }
  }

  @Override
  public boolean onLongClick (View v) {
    if (v.getId() == R.id.btn_build) {
      UI.copyText(String.join("\n", Lang.getAppBuildLabel(), U.getUsefulMetadata(tdlib)), R.string.CopiedText);
    } else if (v.getId() == R.id.btn_drawerItem && drawerTouchHelper != null) {
      drawerTouchHelper.startDrag(getRecyclerView().getChildViewHolder(v));
      return true;
    }
    return false;
  }

  private void showChangeSizeLimit () {
    int sizeLimitOption = MoexConfig.instance().getSizeLimit();
    showSettings(new SettingsWrapBuilder(R.id.btn_changeSizeLimit).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_sizeLimit800, 0, R.string.px800, R.id.btn_changeSizeLimit, sizeLimitOption == MoexConfig.SIZE_LIMIT_800),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_sizeLimit1280, 0, R.string.px1280, R.id.btn_changeSizeLimit, sizeLimitOption == MoexConfig.SIZE_LIMIT_1280),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_sizeLimit2560, 0, R.string.px2560, R.id.btn_changeSizeLimit, sizeLimitOption == MoexConfig.SIZE_LIMIT_2560),
    }).setAllowResize(false).addHeaderItem(Lang.getMarkdownString(this, R.string.SizeLimitDesc)).setIntDelegate((id, result) -> {
      int sizeLimit = result.get(R.id.btn_changeSizeLimit);
      int sizeOption;
      if (sizeLimit == R.id.btn_sizeLimit800) {
        sizeOption = MoexConfig.SIZE_LIMIT_800;
      } else if (sizeLimit == R.id.btn_sizeLimit1280) {
        sizeOption = MoexConfig.SIZE_LIMIT_1280;
      } else {
        sizeOption = MoexConfig.SIZE_LIMIT_2560;
      }

      MoexConfig.instance().setSizeLimit(sizeOption);
      adapter.updateValuedSettingById(R.id.btn_changeSizeLimit);
    }));
  }

  private void showHideMessagePanelOptions () {
    showSettings(new SettingsWrapBuilder(R.id.btn_hideMessagePanelButtons).addHeaderItem(
      new ListItem(ListItem.TYPE_INFO, R.id.text_title, 0, R.string.HideCameraButtonInfo, false)).setRawItems(
      new ListItem[] {
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_disableCameraButton, 0, R.string.DisableCameraButton, MoexConfig.disableCameraButton),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_disableCommandsButton, 0, R.string.DisableCommandsButton, MoexConfig.disableCommandsButton),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_disableRecordButton, 0, R.string.DisableRecordButton, MoexConfig.disableRecordButton),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_disableSendAsButton, 0, R.string.DisableSendAsButton, MoexConfig.disableSendAsButton)
      }).setIntDelegate((id, result) -> {
      if (MoexConfig.disableCameraButton == (result.get(R.id.btn_disableCameraButton) == 0)) {
        MoexConfig.instance().toggleDisableCameraButton();
      }
      if (MoexConfig.disableCommandsButton == (result.get(R.id.btn_disableCommandsButton) == 0)) {
        MoexConfig.instance().toggleDisableCommandsButton();
      }
      if (MoexConfig.disableRecordButton == (result.get(R.id.btn_disableRecordButton) == 0)) {
        MoexConfig.instance().toggleDisableRecordButton();
      }
      if (MoexConfig.disableSendAsButton == (result.get(R.id.btn_disableSendAsButton) == 0)) {
        MoexConfig.instance().toggleDisableSendAsButton();
      }

      adapter.updateValuedSettingById(R.id.btn_hideMessagePanelButtons);
    }));
  }

  private void showHeaderTextOptions () {
    int headerTextOption = MoexConfig.instance().getHeaderText();
    showSettings(new SettingsWrapBuilder(R.id.btn_headerText).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_headerTextChats, 0, R.string.Chats, R.id.btn_headerText, headerTextOption == MoexConfig.HEADER_TEXT_CHATS),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_headerTextMoex, 0, R.string.moexHeaderClient, R.id.btn_headerText, headerTextOption == MoexConfig.HEADER_TEXT_MOEX),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_headerTextUsername, 0, R.string.Username, R.id.btn_headerText, headerTextOption == MoexConfig.HEADER_TEXT_USERNAME),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_headerTextName, 0, R.string.login_FirstName, R.id.btn_headerText, headerTextOption == MoexConfig.HEADER_TEXT_NAME),
    }).setIntDelegate((id, result) -> {
      int headerText = result.get(R.id.btn_headerText);
      int defaultOption;
      if (headerText == R.id.btn_headerTextChats) {
        defaultOption = MoexConfig.HEADER_TEXT_CHATS;
      } else if (headerText == R.id.btn_headerTextName) {
        defaultOption = MoexConfig.HEADER_TEXT_NAME;
      } else if (headerText == R.id.btn_headerTextUsername) {
        defaultOption = MoexConfig.HEADER_TEXT_USERNAME;
      } else {
        defaultOption = MoexConfig.HEADER_TEXT_MOEX;
      }

      MoexConfig.instance().setHeaderText(defaultOption);
      adapter.updateValuedSettingById(R.id.btn_headerText);
    }));
  }

  private void showAutoPauseTypeOptions () {
    int flags = MoexConfig.instance().getAutoPauseMediaTypes();
    showSettings(new SettingsWrapBuilder(R.id.btn_autoPauseMedia).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_autoPauseResume, 0, R.string.AutoPauseMediaResume, R.id.btn_autoPauseResume, MoexConfig.autoPauseResumeSystemPlayback),
      new ListItem(ListItem.TYPE_SHADOW_BOTTOM).setTextColorId(ColorId.background),
      new ListItem(ListItem.TYPE_SHADOW_TOP).setTextColorId(ColorId.background),
      new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.autoPauseTypeVoice, 0, R.string.VoiceMessages, R.id.autoPauseTypeVoice, (flags & MoexConfig.AUTO_PAUSE_MEDIA_VOICE) != 0),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.autoPauseTypeRound, 0, R.string.VideoMessages, R.id.autoPauseTypeRound, (flags & MoexConfig.AUTO_PAUSE_MEDIA_ROUND) != 0),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.autoPauseTypeVideo, 0, R.string.Videos, R.id.autoPauseTypeVideo, (flags & MoexConfig.AUTO_PAUSE_MEDIA_VIDEO) != 0),
    }).setNeedSeparators(false).setIntDelegate((id, result) -> {
      int newFlags = 0;
      if (result.get(R.id.autoPauseTypeVoice) == R.id.autoPauseTypeVoice) newFlags |= MoexConfig.AUTO_PAUSE_MEDIA_VOICE;
      if (result.get(R.id.autoPauseTypeRound) == R.id.autoPauseTypeRound) newFlags |= MoexConfig.AUTO_PAUSE_MEDIA_ROUND;
      if (result.get(R.id.autoPauseTypeVideo) == R.id.autoPauseTypeVideo) newFlags |= MoexConfig.AUTO_PAUSE_MEDIA_VIDEO;
      MoexConfig.instance().setAutoPauseMediaTypes(newFlags);
      MoexConfig.instance().setAutoPauseResumeSystemPlayback(result.get(R.id.btn_autoPauseResume) == R.id.btn_autoPauseResume);
      adapter.updateValuedSettingById(R.id.btn_autoPauseMedia);
    }));
  }

  private void showStickerShapeOptions () {
    showSettings(new SettingsWrapBuilder(R.id.btn_stickerShape).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_stickerShapeDefault, 0, R.string.Default, R.id.btn_stickerShape, MoexConfig.stickerShape == MoexConfig.STICKER_SHAPE_DEFAULT),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_stickerShapeRounded, 0, R.string.StickerShapeRounded, R.id.btn_stickerShape, MoexConfig.stickerShape == MoexConfig.STICKER_SHAPE_ROUNDED),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_stickerShapeBubble, 0, R.string.StickerShapeBubble, R.id.btn_stickerShape, MoexConfig.stickerShape == MoexConfig.STICKER_SHAPE_BUBBLE),
    }).setIntDelegate((id, result) -> {
      int shapeId = result.get(R.id.btn_stickerShape);
      int shape;
      if (shapeId == R.id.btn_stickerShapeRounded) {
        shape = MoexConfig.STICKER_SHAPE_ROUNDED;
      } else if (shapeId == R.id.btn_stickerShapeBubble) {
        shape = MoexConfig.STICKER_SHAPE_BUBBLE;
      } else {
        shape = MoexConfig.STICKER_SHAPE_DEFAULT;
      }
      MoexConfig.instance().setStickerShape(shape);
      adapter.updateValuedSettingById(R.id.btn_stickerShape);
    }));
  }

  private void showStickerTimePositionOptions () {
    ListItem hideTime = new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_disableStickerTimestamp, 0, R.string.DisableStickerTimestamp, R.id.btn_disableStickerTimestamp, MoexConfig.hideStickerTimestamp);
    showSettings(new SettingsWrapBuilder(R.id.btn_stickerTimePosition).setRawItems(new ListItem[] {
      hideTime,
      new ListItem(ListItem.TYPE_SHADOW_BOTTOM).setTextColorId(ColorId.background),
      new ListItem(ListItem.TYPE_SHADOW_TOP).setTextColorId(ColorId.background),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_stickerTimeOverlay, 0, R.string.Default, R.id.btn_stickerTimePosition, MoexConfig.stickerTimePosition == MoexConfig.STICKER_TIME_OVERLAY),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_stickerTimeBelow, 0, R.string.StickerTimeBelow, R.id.btn_stickerTimePosition, MoexConfig.stickerTimePosition == MoexConfig.STICKER_TIME_BELOW),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_stickerTimeBeside, 0, R.string.StickerTimeBeside, R.id.btn_stickerTimePosition, MoexConfig.stickerTimePosition == MoexConfig.STICKER_TIME_BESIDE),
    }).setNeedSeparators(false).setSettingProcessor((item, view, isUpdate) -> {
      if (item.getViewType() == ListItem.TYPE_RADIO_OPTION) {
        view.setEnabledAnimated(!hideTime.isSelected(), isUpdate);
      }
    }).setOnSettingItemClick((view, settingsId, item, doneButton, settingsAdapter, window) -> {
      if (item == hideTime) {
        settingsAdapter.updateAllValuedSettings(it -> it.getViewType() == ListItem.TYPE_RADIO_OPTION);
      }
    }).setIntDelegate((id, result) -> {
      if (MoexConfig.hideStickerTimestamp != (result.get(R.id.btn_disableStickerTimestamp) == R.id.btn_disableStickerTimestamp)) {
        MoexConfig.instance().toggleDisableStickerTimestamp();
      }
      int positionId = result.get(R.id.btn_stickerTimePosition);
      int position;
      if (positionId == R.id.btn_stickerTimeBelow) {
        position = MoexConfig.STICKER_TIME_BELOW;
      } else if (positionId == R.id.btn_stickerTimeBeside) {
        position = MoexConfig.STICKER_TIME_BESIDE;
      } else {
        position = MoexConfig.STICKER_TIME_OVERLAY;
      }
      MoexConfig.instance().setStickerTimePosition(position);
      adapter.updateValuedSettingById(R.id.btn_stickerTimePosition);
    }));
  }

  private void showChannelBottomBarOptions () {
    showSettings(new SettingsWrapBuilder(R.id.btn_channelBottomBar).addHeaderItem(
      new ListItem(ListItem.TYPE_INFO, R.id.text_title, 0, R.string.ChannelBottomBarInfo, false)).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_channelBottomActionDiscuss, 0, R.string.Discuss, R.id.btn_channelBottomBar, MoexConfig.channelBottomAction == MoexConfig.CHANNEL_BOTTOM_ACTION_DISCUSS),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_channelBottomActionMute, 0, R.string.Mute, R.id.btn_channelBottomBar, MoexConfig.channelBottomAction == MoexConfig.CHANNEL_BOTTOM_ACTION_MUTE),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_channelBottomActionDirectMessages, 0, R.string.DirectMessages, R.id.btn_channelBottomBar, MoexConfig.channelBottomAction == MoexConfig.CHANNEL_BOTTOM_ACTION_DIRECT_MESSAGES),
      new ListItem(ListItem.TYPE_SHADOW_BOTTOM).setTextColorId(ColorId.background),
      new ListItem(ListItem.TYPE_SHADOW_TOP).setTextColorId(ColorId.background),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_channelBottomBarCollapse, 0, R.string.CollapseBottomBarOnScroll, R.id.btn_channelBottomBarMode, MoexConfig.channelBottomBarMode == MoexConfig.CHANNEL_BOTTOM_BAR_COLLAPSE),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_hideBottomBar, 0, R.string.HideBottomBar, R.id.btn_channelBottomBarMode, MoexConfig.channelBottomBarMode == MoexConfig.CHANNEL_BOTTOM_BAR_ROUND),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_channelBottomBarStatic, 0, R.string.StaticBottomBar, R.id.btn_channelBottomBarMode, MoexConfig.channelBottomBarMode == MoexConfig.CHANNEL_BOTTOM_BAR_STATIC),
    }).setNeedSeparators(false).setIntDelegate((id, result) -> {
      int actionId = result.get(R.id.btn_channelBottomBar);
      if (actionId == R.id.btn_channelBottomActionMute) {
        MoexConfig.instance().setChannelBottomAction(MoexConfig.CHANNEL_BOTTOM_ACTION_MUTE);
      } else if (actionId == R.id.btn_channelBottomActionDirectMessages) {
        MoexConfig.instance().setChannelBottomAction(MoexConfig.CHANNEL_BOTTOM_ACTION_DIRECT_MESSAGES);
      } else {
        MoexConfig.instance().setChannelBottomAction(MoexConfig.CHANNEL_BOTTOM_ACTION_DISCUSS);
      }
      int modeId = result.get(R.id.btn_channelBottomBarMode);
      if (modeId == R.id.btn_hideBottomBar) {
        MoexConfig.instance().setChannelBottomBarMode(MoexConfig.CHANNEL_BOTTOM_BAR_ROUND);
      } else if (modeId == R.id.btn_channelBottomBarStatic) {
        MoexConfig.instance().setChannelBottomBarMode(MoexConfig.CHANNEL_BOTTOM_BAR_STATIC);
      } else {
        MoexConfig.instance().setChannelBottomBarMode(MoexConfig.CHANNEL_BOTTOM_BAR_COLLAPSE);
      }
      adapter.updateValuedSettingById(R.id.btn_channelBottomBar);
    }));
  }

  private void showRoundVideoCameraOptions () {
    int selected = MoexConfig.instance().getRoundVideos();
    showSettings(new SettingsWrapBuilder(R.id.btn_rearRounds).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.frontRoundVideo, 0, R.string.frontCamera, R.id.btn_rearRounds, selected == MoexConfig.START_WITH_FRONT),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.rearRoundVideo, 0, R.string.RearCamera, R.id.btn_rearRounds, selected == MoexConfig.START_WITH_REAR),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.askRoundVideo, 0, R.string.Ask, R.id.btn_rearRounds, selected == MoexConfig.START_WITH_ASK),
    }).setIntDelegate((id, result) -> {
      int newMode = selected;
      final int resultId = result.get(R.id.btn_rearRounds);
      if (resultId == R.id.frontRoundVideo) {
        newMode = MoexConfig.START_WITH_FRONT;
      } else if (resultId == R.id.rearRoundVideo) {
        newMode = MoexConfig.START_WITH_REAR;
      } else if (resultId == R.id.askRoundVideo) {
        newMode = MoexConfig.START_WITH_ASK;
      }
      MoexConfig.instance().setRoundVideos(newMode);
      adapter.updateValuedSettingById(R.id.btn_rearRounds);
    }));
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected SettingHolder initCustom (ViewGroup parent) {
        stickerPreview = new StickerChatPreviewView(SettingsMoexController.this);
        return new SettingHolder(stickerPreview);
      }

      @NonNull
      @Override
      public SettingHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
        SettingHolder holder = super.onCreateViewHolder(parent, viewType);
        if (category == CATEGORY_DRAWER && viewType == ListItem.TYPE_RADIO_SETTING) {
          holder.itemView.setOnLongClickListener(SettingsMoexController.this);
        }
        return holder;
      }

      @Override
      protected void setSliderValues (ListItem item, SliderWrapView view) {
        super.setSliderValues(item, view);
        view.setShowOnlyValue(item.getId() == R.id.btn_stickerSize);
      }

      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        view.setDrawModifier(item.getDrawModifier());
        int itemId = item.getId();

        if (itemId == R.id.btn_moexCrowdinLink) {
          view.setData(R.string.MoexCrowdinText);
        } else if (itemId == R.id.btn_moexChatLink) {
          view.setData(R.string.moexChat);
        } else if (itemId == R.id.btn_moexChannelLink) {
          view.setData(R.string.moexChannel);
        } else if (itemId == R.id.btn_moexSourceLink) {
          view.setData(R.string.moexGithub);
        } else if (itemId == R.id.btn_hidePhone) {
          view.getToggler().setRadioEnabled(MoexConfig.hidePhoneNumber, isUpdate);
        } else if (itemId == R.id.btn_allowTestDcLogin) {
          view.getToggler().setRadioEnabled(MoexConfig.allowTestDcLogin, isUpdate);
        } else if (itemId == R.id.btn_showIdProfile) {
          view.getToggler().setRadioEnabled(Settings.instance().isExperimentEnabled(Settings.EXPERIMENT_FLAG_SHOW_PEER_IDS), isUpdate);
        } else if (itemId == R.id.btn_hideMessagesBadge) {
          view.getToggler().setRadioEnabled(MoexConfig.hideMessagesBadge, isUpdate);
        } else if (itemId == R.id.btn_changeSizeLimit) {
          int size = MoexConfig.instance().getSizeLimit();
          switch (size) {
            case MoexConfig.SIZE_LIMIT_800:
              view.setData(R.string.px800);
              break;
            case MoexConfig.SIZE_LIMIT_1280:
              view.setData(R.string.px1280);
              break;
            case MoexConfig.SIZE_LIMIT_2560:
              view.setData(R.string.px2560);
              break;
          }
        } else if (itemId == R.id.btn_disableCameraButton) {
          view.getToggler().setRadioEnabled(MoexConfig.disableCameraButton, isUpdate);
        } else if (itemId == R.id.btn_disableRecordButton) {
          view.getToggler().setRadioEnabled(MoexConfig.disableRecordButton, isUpdate);
        } else if (itemId == R.id.btn_disableCommandsButton) {
          view.getToggler().setRadioEnabled(MoexConfig.disableCommandsButton, isUpdate);
        } else if (itemId == R.id.btn_disableSendAsButton) {
          view.getToggler().setRadioEnabled(MoexConfig.disableSendAsButton, isUpdate);
        } else if (itemId == R.id.btn_squareAvatar) {
          view.getToggler().setRadioEnabled(MoexConfig.squareAvatar, isUpdate);
        } else if (itemId == R.id.btn_blurDrawer) {
          view.getToggler().setRadioEnabled(MoexConfig.blurDrawer, isUpdate);
        } else if (itemId == R.id.btn_autoPauseMedia) {
          int flags = MoexConfig.instance().getAutoPauseMediaTypes();
          view.getToggler().setRadioEnabled(flags != 0, isUpdate);
          if (flags == MoexConfig.AUTO_PAUSE_MEDIA_ALL) {
            view.setData(R.string.AllMedia);
          } else if (flags == 0) {
            view.setData(R.string.Off);
          } else {
            StringBuilder sb = new StringBuilder();
            if ((flags & MoexConfig.AUTO_PAUSE_MEDIA_VOICE) != 0)
              sb.append(Lang.getString(R.string.VoiceMessages));
            if ((flags & MoexConfig.AUTO_PAUSE_MEDIA_ROUND) != 0)
              sb.append(sb.length() > 0 ? ", " : "").append(Lang.getString(R.string.VideoMessages));
            if ((flags & MoexConfig.AUTO_PAUSE_MEDIA_VIDEO) != 0)
              sb.append(sb.length() > 0 ? ", " : "").append(Lang.getString(R.string.Videos));
            view.setData(sb.toString());
          }
        } else if (itemId == R.id.btn_headerText) {
          int mode = MoexConfig.instance().getHeaderText();
          switch (mode) {
            case MoexConfig.HEADER_TEXT_CHATS:
              view.setData(R.string.Chats);
              break;
            case MoexConfig.HEADER_TEXT_MOEX:
              view.setData(R.string.moexHeaderClient);
              break;
            case MoexConfig.HEADER_TEXT_USERNAME:
              view.setData(R.string.Username);
              break;
            case MoexConfig.HEADER_TEXT_NAME:
              view.setData(R.string.login_FirstName);
              break;
          }
        } else if (itemId == R.id.btn_disableReactions) {
          view.getToggler().setRadioEnabled(MoexConfig.disableReactions, isUpdate);
        } else if (itemId == R.id.btn_hideMessagePanelButtons) {
          StringBuilder b = new StringBuilder();
          String separator = Lang.getConcatSeparator();

          if (MoexConfig.disableCameraButton) {
            if (b.length() > 0) b.append(separator);
            b.append(Lang.getString(R.string.DisableCameraButton));
          }
          if (MoexConfig.disableRecordButton) {
            if (b.length() > 0) b.append(separator);
            b.append(Lang.getString(R.string.DisableRecordButton));
          }
          if (MoexConfig.disableCommandsButton) {
            if (b.length() > 0) b.append(separator);
            b.append(Lang.getString(R.string.DisableCommandsButton));
          }
          if (MoexConfig.disableSendAsButton) {
            if (b.length() > 0) b.append(separator);
            b.append(Lang.getString(R.string.DisableSendAsButton));
          }

          view.setData(b.length() == 0 ? Lang.getString(R.string.BioNone) : b.toString());
        } else if (itemId == R.id.btn_channelBottomBar) {
          String action = Lang.getString(MoexConfig.channelBottomAction == MoexConfig.CHANNEL_BOTTOM_ACTION_MUTE ? R.string.Mute :
            MoexConfig.channelBottomAction == MoexConfig.CHANNEL_BOTTOM_ACTION_DIRECT_MESSAGES ? R.string.DirectMessages : R.string.Discuss);
          view.setData(MoexConfig.channelBottomBarMode == MoexConfig.CHANNEL_BOTTOM_BAR_COLLAPSE ? action :
            action + Lang.getConcatSeparator() + Lang.getString(MoexConfig.channelBottomBarMode == MoexConfig.CHANNEL_BOTTOM_BAR_ROUND ? R.string.HideBottomBar : R.string.StaticBottomBar));
        } else if (itemId == R.id.btn_stickerShape) {
          view.setData(MoexConfig.stickerShape == MoexConfig.STICKER_SHAPE_ROUNDED ? R.string.StickerShapeRounded :
            MoexConfig.stickerShape == MoexConfig.STICKER_SHAPE_BUBBLE ? R.string.StickerShapeBubble : R.string.Default);
        } else if (itemId == R.id.btn_stickerTimePosition) {
          view.setData(MoexConfig.hideStickerTimestamp ? R.string.Off :
            MoexConfig.stickerTimePosition == MoexConfig.STICKER_TIME_BELOW ? R.string.StickerTimeBelow :
            MoexConfig.stickerTimePosition == MoexConfig.STICKER_TIME_BESIDE ? R.string.StickerTimeBeside : R.string.Default);
        } else if (itemId == R.id.btn_rememberOptions) {
          view.getToggler().setRadioEnabled(MoexConfig.rememberOptions, isUpdate);
        } else if (itemId == R.id.btn_typingInstead) {
          view.getToggler().setRadioEnabled(MoexConfig.typingInsteadChoosing, isUpdate);
        } else if (itemId == R.id.btn_darkenDrawer) {
          view.getToggler().setRadioEnabled(MoexConfig.darkenDrawer, isUpdate);
        } else if (itemId == R.id.btn_drawerItem || itemId == R.id.btn_night) {
          view.getToggler().setRadioEnabled(MoexConfig.isDrawerItemVisible((int) item.getLongId()), isUpdate);
          view.getToggler().setDisabled(item.getLongId() == MoexConfig.DRAWER_ITEM_SETTINGS, isUpdate);
        } else if (itemId == R.id.btn_silent) {
          view.getToggler().setRadioEnabled(MoexConfig.silentMessage, isUpdate);
        } else if (itemId == R.id.btn_toggleEdgeAnimSide) {
          updateSettingView(view, item, isUpdate);
        } else if (itemId == R.id.btn_rearRounds) {
          switch (MoexConfig.instance().getRoundVideos()) {
            case MoexConfig.START_WITH_FRONT:
              view.setData(R.string.frontCamera);
              break;
            case MoexConfig.START_WITH_REAR:
              view.setData(R.string.RearCamera);
              break;
            case MoexConfig.START_WITH_ASK:
              view.setData(R.string.Ask);
              break;
          }
        } else if (itemId == R.id.btn_headerAvatar) {
          view.getToggler().setRadioEnabled(MoexConfig.headerAvatar, isUpdate);
        } else if (itemId == R.id.btn_crashReports) {
          view.getToggler().setRadioEnabled(MoexConfig.crashReports, isUpdate);
        }
      }
    };

    adapter.setSliderChangeListener((wrapView, value, valueMax, valueIndex, isFinished) -> {
      if (wrapView.getId() == R.id.btn_stickerSize) {
        if (stickerPreview != null) {
          stickerPreview.setHeightLocked(!isFinished);
        }
        MoexConfig.instance().setStickerSize(MoexConfig.STICKER_SIZE_MIN + valueIndex * MoexConfig.STICKER_SIZE_STEP);
      }
    });

    ArrayList<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));

    switch (category) {
      case CATEGORY_GENERAL:
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.GeneralMoexSettings));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_hideMessagesBadge, 0, R.string.hideMessagesBadge));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_headerText, 0, R.string.changeHeaderText));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_headerAvatar, 0, R.string.HeaderAvatar));
        if (Config.EDGE_TO_EDGE_AVAILABLE) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleEdgeAnimSide, 0, R.string.RightSwipeEdgeAnimation).setLongId(Settings.SETTING_FLAG_FORCE_DEFAULT_ANIMATION_FOR_RIGHT_SWIPE_EDGE).setBoolValue(true));
        }
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        if (Config.EDGE_TO_EDGE_AVAILABLE) {
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.RightSwipeEdgeAnimationInfo));
        }

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.ProfileOptions));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_showIdProfile, 0, R.string.showIdProfile));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_hidePhone, 0, R.string.hidePhoneNumber));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        break;
      case CATEGORY_INTERFACE:
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.DrawerOptions));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_blurDrawer, 0, R.string.MoexBlurDrawer));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_darkenDrawer, 0, R.string.MoexDarkenDrawer));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_drawerItems, 0, R.string.DrawerItems));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexChatsHeader));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_squareAvatar, 0, R.string.SquareAvatar));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_disableReactions, 0, R.string.DisableReactions));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexHideButtons));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_hideMessagePanelButtons, 0, R.string.HideMessagePanelButtons));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_rearRounds, 0, R.string.SelectRoundVideos));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_channelBottomBar, 0, R.string.ChannelBottomBar));
        break;
      case CATEGORY_CHATS:
        String[] stickerSizes = new String[(MoexConfig.STICKER_SIZE_MAX - MoexConfig.STICKER_SIZE_MIN) / MoexConfig.STICKER_SIZE_STEP + 1];
        for (int i = 0; i < stickerSizes.length; i++) {
          stickerSizes[i] = Lang.getString(R.string.StickerSizeDp, MoexConfig.STICKER_SIZE_MIN + i * MoexConfig.STICKER_SIZE_STEP);
        }
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexStickersCount));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_CUSTOM_SINGLE, R.id.stickerAppearancePreview));
        items.add(new ListItem(ListItem.TYPE_SLIDER, R.id.btn_stickerSize, 0, R.string.FileSize, false)
          .setSliderInfo(stickerSizes, (MoexConfig.stickerSize - MoexConfig.STICKER_SIZE_MIN) / MoexConfig.STICKER_SIZE_STEP));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_stickerShape, 0, R.string.StickerShape));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_stickerTimePosition, 0, R.string.StickerTimePosition));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        if (!tdlib.settings().useBubbles()) {
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.StickerTimeBubblesOnly));
        }

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.ActivityOptions));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_rememberOptions, 0, R.string.RememberOptions));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.RememberOptionsInfo), false));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_silent, 0, R.string.SilentMessage));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_typingInstead, 0, R.string.TypingInstead));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.TypingInsteadInfo), false));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.AutoPauseMedia));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_autoPauseMedia, 0, R.string.AutoPauseMedia));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.AutoPauseMediaHint));
        break;
      case CATEGORY_MISC:
        if (!BuildConfig.EXPERIMENTAL) {
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_crashReports, 0, R.string.SendCrashReports));
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.SendCrashReportsInfo));
        }

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.ExperimentalOptions));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_changeSizeLimit, 0, R.string.changeSizeLimit));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.changeSizeLimitInfo), false));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_allowTestDcLogin, 0, R.string.AllowTestDcLogin));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.AllowTestDcLoginInfo), false));
        break;
      case CATEGORY_DRAWER:
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        for (int drawerItem : MoexConfig.instance().getDrawerOrder()) {
          int iconRes, stringRes;
          switch (drawerItem) {
            case MoexConfig.DRAWER_ITEM_PROFILE:
              iconRes = R.drawable.baseline_account_circle_24;
              stringRes = R.string.ProfileOptions;
              break;
            case MoexConfig.DRAWER_ITEM_CONTACTS:
              iconRes = R.drawable.baseline_perm_contact_calendar_24;
              stringRes = R.string.Contacts;
              break;
            case MoexConfig.DRAWER_ITEM_ARCHIVE:
              iconRes = R.drawable.baseline_archive_24;
              stringRes = R.string.OpenArchive;
              break;
            case MoexConfig.DRAWER_ITEM_CALLS:
              if (!Settings.instance().chatFoldersEnabled()) {
                continue;
              }
              iconRes = R.drawable.baseline_call_24;
              stringRes = R.string.Calls;
              break;
            case MoexConfig.DRAWER_ITEM_SAVED_MESSAGES:
              iconRes = R.drawable.baseline_bookmark_24;
              stringRes = R.string.SavedMessages;
              break;
            case MoexConfig.DRAWER_ITEM_QR_LOGIN:
              iconRes = R.drawable.xt3000_baseline_qrcode_scan_24;
              stringRes = R.string.ScanQR;
              break;
            case MoexConfig.DRAWER_ITEM_SETTINGS:
              iconRes = R.drawable.baseline_settings_24;
              stringRes = R.string.Settings;
              break;
            case MoexConfig.DRAWER_ITEM_MOEX_SETTINGS:
              iconRes = R.drawable.templarian_baseline_flask_24;
              stringRes = R.string.MoexSettings;
              break;
            case MoexConfig.DRAWER_ITEM_PROXY:
              iconRes = R.drawable.baseline_security_24;
              stringRes = R.string.Proxy;
              break;
            case MoexConfig.DRAWER_ITEM_HELP:
              iconRes = R.drawable.baseline_help_24;
              stringRes = R.string.Help;
              break;
            default:
              continue;
          }
          if (items.get(items.size() - 1).getViewType() != ListItem.TYPE_SHADOW_TOP) {
            items.add(new ListItem(ListItem.TYPE_SEPARATOR));
          }
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_drawerItem, iconRes, stringRes).setLongId(drawerItem));
        }
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_night, R.drawable.baseline_brightness_2_24, R.string.NightMode).setLongId(MoexConfig.DRAWER_ITEM_NIGHT_MODE));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.HoldAndDragToReorder));
        break;
      default:
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexAbout));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.MoexAboutText), false));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexCategories));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_GeneralMoexSettings, R.drawable.baseline_settings_24, R.string.GeneralMoexSettings));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_InterfaceMoexSettings, R.drawable.baseline_extension_24, R.string.InterfaceMoexSettings));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_ChatsMoexSettings, R.drawable.baseline_chat_bubble_24, R.string.ChatsMoexSettings));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_MiscMoexSettings, R.drawable.baseline_layers_24, R.string.Other));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexPlugins));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_plugins, R.drawable.baseline_extension_24, R.string.MoexPlugins));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.MoexLinks));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_moexCrowdinLink, R.drawable.baseline_translate_24, R.string.Translate));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_moexChatLink, R.drawable.outline_forum_24, R.string.MoexChatText));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_moexChannelLink, R.drawable.baseline_link_24, R.string.MoexChannelText));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_moexSourceLink, R.drawable.baseline_code_24, R.string.MoexSourceText));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_BUILD_NO, R.id.btn_build, 0, Lang.getAppBuildLabel(), false));
        break;
    }
    adapter.setItems(items, false);
    recyclerView.setAdapter(adapter);

    if (category == CATEGORY_DRAWER) {
      drawerTouchHelper = RemoveHelper.attach(recyclerView, new RemoveHelper.ExtendedCallback() {
        @Override
        public boolean isLongPressDragEnabled () {
          return false;
        }

        @Override
        public int makeDragFlags (RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder) {
          return viewHolder.itemView.getId() == R.id.btn_drawerItem ? ItemTouchHelper.UP | ItemTouchHelper.DOWN : 0;
        }

        @Override
        public boolean canDropOver (RecyclerView recyclerView, RecyclerView.ViewHolder current, RecyclerView.ViewHolder target) {
          return target.itemView.getId() == R.id.btn_drawerItem;
        }

        @Override
        public boolean onMove (RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, RecyclerView.ViewHolder target) {
          int fromPosition = viewHolder.getBindingAdapterPosition();
          int toPosition = target.getBindingAdapterPosition();
          if (fromPosition == RecyclerView.NO_POSITION || toPosition == RecyclerView.NO_POSITION || fromPosition == toPosition) {
            return false;
          }
          adapter.moveItem(fromPosition, toPosition);
          adapter.moveItem(fromPosition, toPosition > fromPosition ? toPosition - 1 : toPosition + 1);
          return true;
        }

        @Override
        public void onCompleteMovement (int fromPosition, int toPosition) {
          IntList order = new IntList(adapter.getItems().size());
          for (ListItem item : adapter.getItems()) {
            if (item.getId() == R.id.btn_drawerItem) {
              order.append((int) item.getLongId());
            }
          }
          MoexConfig.instance().setDrawerOrder(order.get());
        }

        @Override
        public boolean canRemove (RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, int position) {
          return false;
        }

        @Override
        public void onRemove (RecyclerView.ViewHolder viewHolder) { }
      });
    }
  }
}