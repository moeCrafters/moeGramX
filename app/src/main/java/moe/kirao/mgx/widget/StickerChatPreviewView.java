package moe.kirao.mgx.widget;

import android.view.MotionEvent;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.ui.MessagesController;

import java.util.ArrayList;

import me.vkryl.android.widget.FrameLayoutFix;
import moe.kirao.mgx.MoexConfig;

public class StickerChatPreviewView extends FrameLayoutFix {
  private final MessagesController controller;
  private boolean heightLocked;

  public StickerChatPreviewView (ViewController<?> parent) {
    super(parent.context());
    setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

    controller = new MessagesController(parent.context(), parent.tdlib());
    controller.setParentWrapper(parent);
    controller.setArguments(new MessagesController.Arguments(MessagesController.PREVIEW_MODE_STICKER_APPEARANCE, null, null));
    addView(controller.getValue(), FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    parent.addDestroyListener(controller::destroy);

    controller.getManager().getAdapter().registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
      @Override
      public void onChanged () {
        requestLayout();
      }

      @Override
      public void onItemRangeInserted (int positionStart, int itemCount) {
        requestLayout();
      }
    });
  }

  public void setHeightLocked (boolean heightLocked) {
    if (this.heightLocked != heightLocked) {
      this.heightLocked = heightLocked;
      if (!heightLocked) {
        requestLayout();
      }
    }
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    int height = heightLocked ? getMeasuredHeight() : 0;
    if (height == 0) {
      ArrayList<TGMessage> messages = controller.getManager().getAdapter().getItems();
      if (messages != null) {
        for (TGMessage message : messages) {
          height += message.getHeight();
        }
      }
      height = height != 0 ? height + Screen.dp(6f) : Screen.dp(MoexConfig.stickerSize + 100);
    }
    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
  }

  @Override
  public boolean dispatchTouchEvent (MotionEvent event) {
    return false;
  }
}
