/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 13/02/2016 at 12:53
 */
package org.thunderdog.challegram.navigation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.telegram.GlobalAccountListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ThemeDelegate;
import org.thunderdog.challegram.theme.ThemedColorAnimator;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BounceAnimator;
import me.vkryl.android.util.SingleViewProvider;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;
import me.vkryl.core.lambda.Destroyable;
import moe.kirao.mgx.MoexConfig;

public class BackHeaderButton extends HeaderButton implements View.OnClickListener, GlobalAccountListener, MoexConfig.SettingsChangeListener, Destroyable {
  public static final int TYPE_NONE = 1;
  public static final int TYPE_MENU = 2;
  public static final int TYPE_BACK = 3;
  public static final int TYPE_CLOSE = 4;

  private boolean reverseAngle;
  private float factor;

  private HeaderView parentHeader;
  private final Paint paint;
  private boolean allowAccountAvatar;
  private @Nullable AvatarReceiver avatarReceiver;

  public BackHeaderButton (Context context) {
    super(context);

    paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    paint.setStrokeWidth(Screen.dp(2f));
    paint.setColor(Theme.headerBackColor());
  }

  public void allowAccountAvatar () {
    this.allowAccountAvatar = true;
  }

  private void updateAvatar () {
    if (!MoexConfig.headerAvatar) {
      if (avatarReceiver != null) {
        avatarReceiver.clear();
        invalidate();
      }
      return;
    }
    if (avatarReceiver == null) {
      avatarReceiver = new AvatarReceiver(this);
      layoutAvatar();
    }
    TdlibManager manager = TdlibManager.instance();
    Tdlib tdlib = manager.currentNoWakeup();
    avatarReceiver.requestUser(tdlib, manager.currentAccount().getKnownUserId(), AvatarReceiver.Options.NONE);
    invalidate();
  }

  private void layoutAvatar () {
    if (avatarReceiver != null) {
      int centerX = getPaddingLeft() + getMeasuredWidth() / 2;
      int centerY = getMeasuredHeight() / 2;
      int radius = Screen.dp(15f);
      avatarReceiver.setBounds(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
    }
  }

  @Override
  protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
    super.onLayout(changed, left, top, right, bottom);
    layoutAvatar();
  }

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    if (allowAccountAvatar) {
      if (avatarReceiver != null) {
        avatarReceiver.attach();
      }
      TdlibManager.instance().global().addAccountListener(this);
      MoexConfig.instance().addSettingsListener(this);
      updateAvatar();
    }
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    if (allowAccountAvatar) {
      if (avatarReceiver != null) {
        avatarReceiver.detach();
      }
      TdlibManager.instance().global().removeAccountListener(this);
      MoexConfig.instance().removeSettingsListener(this);
    }
  }

  @Override
  public void performDestroy () {
    if (avatarReceiver != null) {
      avatarReceiver.destroy();
    }
  }

  @Override
  public void onSettingsChanged (String key, Object newSettings, Object oldSettings) {
    if (key.equals(MoexConfig.KEY_HEADER_AVATAR)) {
      updateAvatar();
    }
  }

  @Override
  public void onAccountSwitched (TdlibAccount newAccount, TdApi.User profile, int reason, TdlibAccount oldAccount) {
    updateAvatar();
  }

  @Override
  public void onAccountProfileChanged (TdlibAccount account, TdApi.User profile, boolean isCurrent, boolean isLoaded) {
    if (isCurrent) {
      updateAvatar();
    }
  }

  private int color;

  public void setColor (int color) {
    if (this.color != color) {
      this.color = color;
      paint.setColor(color);
      invalidate();
    }
  }

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    if (parentHeader != null && e.getAction() == MotionEvent.ACTION_DOWN) {
      parentHeader.onBackTouchDown(e);
    }
    return super.onTouchEvent(e);
  }

  public int getColor () {
    return color;
  }

  public void setParentHeader (HeaderView parent) {
    this.parentHeader = parent;
  }

  public void setIsReverse (boolean isReverse) {
    this.reverseAngle = isReverse;
  }

  public float getFactor () {
    return factor;
  }

  public void setFactor (float factor) {
    if (this.factor != factor) {
      this.factor = factor;
      invalidate();
    }
  }

  public static float toButtonFactor (int type) {
    switch (type) {
      case BackHeaderButton.TYPE_NONE:
      case BackHeaderButton.TYPE_MENU:
        return 0f;
      case BackHeaderButton.TYPE_BACK:
        return 1f;
      case BackHeaderButton.TYPE_CLOSE:
        return 2f;
    }
    return 0f;
  }

  public void setButtonFactor (int type) {
    if (type != BackHeaderButton.TYPE_NONE) {
      setFactor(toButtonFactor(type));
    }
  }

  @Override
  public void onClick (View view) {
    if (parentHeader != null) {
      if (parentHeader.inSelectMode()) {
        parentHeader.closeSelectMode(true, true);
        return;
      }
      if (parentHeader.inSearchMode()) {
        parentHeader.closeSearchMode(true, null);
        return;
      }
    }
    BaseActivity context = UI.getContext(getContext());
    if (context != null) {
      if (this.factor == 0f) { // Menu button
        if (context.getDrawer() != null && !context.getDrawer().isVisible()) {
          context.getDrawer().open();
        }
      } else {
        context.performBackPress(true);
      }
    }
  }

  private final ThemedColorAnimator menuHintBadgeColor = new ThemedColorAnimator(this, AnimatorUtils.DECELERATE_INTERPOLATOR, 180l, ColorId.headerBadgeFailed);
  private final BounceAnimator menuHintBadgeVisible = new BounceAnimator(new SingleViewProvider(this));

  public void hideMenuBadge (boolean animated) {
    setMenuBadge(ColorId.NONE, null, animated);
  }

  public void setMenuBadge (@ColorId int colorId, boolean animated) {
    setMenuBadge(colorId, null, animated);
  }

  public void setMenuBadge (@ColorId int colorId, @Nullable ThemeDelegate forcedTheme, boolean animated) {
    animated = animated && (factor >= 0f && factor < 1f);
    boolean needShow = colorId != ColorId.NONE;
    if (needShow) {
      menuHintBadgeColor.setValue(colorId, forcedTheme, animated && menuHintBadgeVisible.getFloatValue() > 0f);
    }
    menuHintBadgeVisible.setValue(needShow, animated);
  }

  @Override
  public void onDraw (Canvas c) {
    super.onDraw(c);

    boolean reverseAngle = Lang.rtl() != this.reverseAngle;

    int centerX = getPaddingLeft() + getMeasuredWidth() / 2;
    int centerY = getMeasuredHeight() / 2;
    float scale = 1f - Math.min(factor, 1f) * .12f;
    float badgeVisibility = MathUtils.clamp(1f - factor) * menuHintBadgeVisible.getFloatValue();

    float avatarFactor = MoexConfig.headerAvatar && avatarReceiver != null && !avatarReceiver.isEmpty() ? 1f - MathUtils.clamp(factor) : 0f;
    if (avatarFactor > 0f) {
      c.save();
      c.scale(scale, scale, centerX, centerY);
      avatarReceiver.setPaintAlpha(avatarFactor);
      if (avatarReceiver.needPlaceholder()) {
        avatarReceiver.drawPlaceholderRounded(c, avatarReceiver.getDisplayRadius(), ColorUtils.alphaColor(avatarFactor, Theme.placeholderColor()));
      }
      avatarReceiver.draw(c);
      avatarReceiver.restorePaintAlpha();
      if (badgeVisibility > 0f) {
        // Top corner of the avatar shape, mirroring DrawAlgorithms.drawOnline
        float displayRadius = avatarReceiver.getDisplayRadius();
        float cornerOffset = displayRadius - displayRadius * (float) Math.sin(Math.toRadians(45f));
        float badgeCenterX = Lang.rtl() ? avatarReceiver.getLeft() + cornerOffset : avatarReceiver.getRight() - cornerOffset;
        drawMenuBadge(c, badgeCenterX, avatarReceiver.getTop() + cornerOffset, badgeVisibility);
      }
      c.restore();
    }

    c.save();
    c.translate(centerX, centerY);
    c.scale(scale, scale);
    int _9 = Screen.dp(9f);
    int _85 = Screen.dp(8.5f);
    int _5 = Screen.dp(5f);
    int _35 = Screen.dp(3.5f);
    int _05 = Screen.dp(0.5f);
    int _1 = Screen.dp(1f);

    if (factor <= 1f) {
      c.rotate(factor * (reverseAngle ? -180f : 180f));

      final float startY = _5 + _35 * Math.abs(factor);
      final float endY = _5 * (1 - Math.abs(factor)) - _05 * Math.abs(factor);

      float startX, endX;
      if (Lang.rtl()) {
        startX = _9 - _85 * Math.abs(factor);
        endX = -_9 + _05 * Math.abs(factor);
      } else {
        startX = -_9 + _85 * Math.abs(factor);
        endX = _9 - _05 * Math.abs(factor);
      }

      if (avatarFactor < 1f) {
        int lineColor = paint.getColor();
        if (avatarFactor > 0f) {
          paint.setColor(ColorUtils.alphaColor(factor, lineColor));
        }
        c.drawLine(-_9, 0, _9 - _1 * factor, 0, paint);
        c.drawLine(startX, -startY, endX, -endY, paint);
        c.drawLine(startX, startY, endX, endY, paint);
        if (avatarFactor > 0f) {
          paint.setColor(lineColor);
        }
      }

      if (badgeVisibility > 0f && avatarFactor == 0f) {
        drawMenuBadge(c, endX, -endY - Screen.dp(1.5f), badgeVisibility);
      }
    } else {
      float factor = this.factor - 1f;

      c.rotate((reverseAngle ? 180 + (factor * -135f) : 180f + (factor * 135f)) * (Lang.rtl() ? -1 : 1));

      c.drawLine(-_9, 0, _9 - _1, 0, paint);

      float xDiff = (_9 - _05 + _9 - _85) * factor;

      if (Lang.rtl()) {
        float startX, endX;
        startX = _9 - _85;
        endX = -_9 + _05;

        final float startY = _5 + _35;
        final float endY = -_05;

        c.drawLine(startX, -startY, endX + xDiff, -endY, paint);
        c.drawLine(startX, startY, endX + xDiff, endY, paint);
      } else {
        c.drawLine(-_9 + _85, -_5 - _35, _9 - _05 - xDiff, _05, paint);
        c.drawLine(-_9 + _85, _5 + _35,  _9 - _05 - xDiff, -_05, paint);
      }
    }

    c.restore();
  }

  private void drawMenuBadge (Canvas c, float centerX, float centerY, float visibility) {
    int cutoutColor = parentHeader.getFilling().getColor();
    int badgeColor = ColorUtils.alphaColor(MathUtils.clamp(visibility), menuHintBadgeColor.getIntValue());
    c.drawCircle(centerX, centerY, Screen.dp(4.5f) * visibility, Paints.fillingPaint(cutoutColor));
    c.drawCircle(centerX, centerY, Screen.dp(3f) * visibility, Paints.fillingPaint(badgeColor));
  }
}
