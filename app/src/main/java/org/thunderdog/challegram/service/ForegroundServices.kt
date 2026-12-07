package org.thunderdog.challegram.service

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import me.vkryl.core.lambda.RunnableBool
import moe.kirao.mgx.KeepAliveHelper
import org.thunderdog.challegram.telegram.TdlibNotificationManager

inline fun <reified T : BaseForegroundService> start(
  context: Context,
  task: CharSequence,
  text: CharSequence?,
  channelId: String,
  @DrawableRes iconRes: Int,
  pushId: Long,
  accountId: Int,
  after: RunnableBool
) = BaseForegroundService.startTask(
  T::class.java, context, task, text, channelId, iconRes, pushId, accountId, after
)

inline fun <reified T : BaseForegroundService> stop(
  context: Context,
  pushId: Long,
  accountId: Int
) = BaseForegroundService.stopTask(
T::class.java, context, pushId, accountId
)

class FetchNotificationService : BaseForegroundService() {
  override fun newRestartIntent(): Intent? = KeepAliveHelper.newRestartIntent(this)

  override fun getForegroundNotificationId(): Int = TdlibNotificationManager.ID_FOREGROUND_FETCH_TASK

  override fun onDestroy() {
    super.onDestroy()
    KeepAliveHelper.onServiceDestroyed()
  }

  companion object {
    @JvmStatic fun startForegroundTask(
      context: Context,
      task: CharSequence,
      text: CharSequence?,
      channelId: String,
      @DrawableRes iconRes: Int,
      pushId: Long,
      accountId: Int,
      after: RunnableBool
    ) =
      start<FetchNotificationService>(
        context,
        task,
        text,
        channelId,
        iconRes,
        pushId,
        accountId,
        after
      )

    @JvmStatic fun stopForegroundTask(
      context: Context,
      pushId: Long,
      accountId: Int,
    ) =
      stop<FetchNotificationService>(
        context,
        pushId,
        accountId
      )
  }
}

class SyncContactsService : BaseForegroundService() {
  companion object {
    @JvmStatic fun startForegroundTask(
      context: Context,
      task: CharSequence,
      text: CharSequence?,
      channelId: String,
      @DrawableRes iconRes: Int,
      pushId: Long,
      accountId: Int,
      after: RunnableBool
    ) =
      start<SyncContactsService>(
        context,
        task,
        text,
        channelId,
        iconRes,
        pushId,
        accountId,
        after
      )

    @JvmStatic fun stopForegroundTask(
      context: Context,
      pushId: Long,
      accountId: Int,
    ) =
      stop<SyncContactsService>(
        context,
        pushId,
        accountId
      )
  }
}