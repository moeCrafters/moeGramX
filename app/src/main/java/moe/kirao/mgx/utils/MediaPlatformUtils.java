package moe.kirao.mgx.utils;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;

public class MediaPlatformUtils {
  @Nullable
  public static TdApi.FormattedText getPlatformText (TdApi.MessageContent content) {
    String platform = detectPlatform(content);
    if (platform == null) {
      return null;
    }
    String text = Lang.getString(R.string.PhotoSentFrom, platform);
    int start = text.indexOf(platform);
    return new TdApi.FormattedText(text, start >= 0 ? new TdApi.TextEntity[] {
      new TdApi.TextEntity(start, platform.length(), new TdApi.TextEntityTypeBold())
    } : new TdApi.TextEntity[0]);
  }

  @Nullable
  public static String detectPlatform (TdApi.MessageContent content) {
    if (content.getConstructor() != TdApi.MessagePhoto.CONSTRUCTOR) {
      return null;
    }
    TdApi.PhotoSize[] sizes = ((TdApi.MessagePhoto) content).photo.sizes;
    if (sizes.length == 0) {
      return null;
    }
    TdApi.File file = sizes[sizes.length - 1].photo;
    return TD.isFileLoaded(file) ? SystemUtils.identifyFileHeader(file.local.path, 64) : null;
  }
}
