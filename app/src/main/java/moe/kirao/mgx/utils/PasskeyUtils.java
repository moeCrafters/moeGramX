package moe.kirao.mgx.utils;

import android.content.Context;
import android.os.CancellationSignal;
import android.util.Base64;
import android.widget.Toast;

import androidx.annotation.StringRes;

import org.drinkless.tdlib.TdApi;
import org.json.JSONObject;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.UI;

import java.nio.charset.StandardCharsets;

import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableData;
import tgx.flavor.PasskeyCredentials;

public class PasskeyUtils {
  public static final int FAILURE_CANCELLED = 0;
  public static final int FAILURE_UNAVAILABLE = 1;
  public static final int FAILURE_EXISTS = 2;
  public static final int FAILURE_REFUSED = 3;
  public static final int FAILURE_INVALID = 4;

  public static boolean isSupported (Context context) {
    return PasskeyCredentials.isAvailable(context);
  }

  public static void create (ViewController<?> context, RunnableData<TdApi.Passkey> after) {
    RunnableData<TdApi.Passkey> done = passkey -> context.runOnUiThreadOptional(() -> after.runWithData(passkey));
    context.tdlib().send(new TdApi.GetPasskeyParameters(), parameters -> UI.post(() -> {
      JSONObject publicKey;
      String origin, clientData;
      try {
        publicKey = new JSONObject(parameters.text).getJSONObject("publicKey");
        origin = "https://" + publicKey.getJSONObject("rp").getString("id");
        clientData = new JSONObject()
          .put("type", "webauthn.create")
          .put("challenge", publicKey.getString("challenge"))
          .put("origin", origin)
          .toString();
      } catch (Exception e) {
        Log.e("Cannot read passkey registration parameters", e);
        UI.showToast(R.string.PasskeyInvalidResponse, Toast.LENGTH_SHORT);
        done.runWithData(null);
        return;
      }

      byte[] clientDataBytes = clientData.getBytes(StandardCharsets.UTF_8);
      PasskeyCredentials.create(context.context(), publicKey.toString(), U.computeSHA256(clientDataBytes, 0, clientDataBytes.length), origin, registrationJson -> {
        byte[] attestationObject;
        try {
          JSONObject json = new JSONObject(registrationJson);
          attestationObject = Base64.decode(json.getJSONObject("response").getString("attestationObject"), Base64.URL_SAFE);
        } catch (Exception e) {
          Log.e("Cannot read passkey registration response", e);
          UI.showToast(R.string.PasskeyInvalidResponse, Toast.LENGTH_SHORT);
          done.runWithData(null);
          return;
        }
        context.tdlib().send(new TdApi.AddLoginPasskey(clientData, attestationObject), done, error -> {
          UI.showError(error);
          done.runWithData(null);
        });
      }, failure -> {
        switch (failure) {
          case FAILURE_UNAVAILABLE, FAILURE_REFUSED -> showUnavailable(context, R.string.PasskeyUnsupportedTitle, R.string.PasskeyUnsupportedInfo);
          case FAILURE_EXISTS -> UI.showToast(R.string.PasskeyExists, Toast.LENGTH_SHORT);
          case FAILURE_INVALID -> UI.showToast(R.string.PasskeyInvalidResponse, Toast.LENGTH_SHORT);
        }
        done.runWithData(null);
      });
    }), error -> {
      UI.showError(error);
      done.runWithData(null);
    });
  }

  public static Runnable login (ViewController<?> context, boolean silent, Runnable after) {
    Tdlib tdlib = context.tdlib();
    Runnable done = () -> context.runOnUiThreadOptional(after);
    CancellationSignal cancellationSignal = new CancellationSignal();
    tdlib.awaitReadyOrWaitingForData(() -> tdlib.send(new TdApi.GetAuthenticationPasskeyParameters(), parameters -> UI.post(() -> {
      if (cancellationSignal.isCanceled()) {
        return;
      }
      JSONObject publicKey;
      String origin, clientData;
      try {
        publicKey = new JSONObject(parameters.text).getJSONObject("publicKey");
        origin = "https://" + publicKey.getString("rpId");
        clientData = new JSONObject()
          .put("type", "webauthn.get")
          .put("challenge", publicKey.getString("challenge"))
          .put("origin", origin)
          .toString();
      } catch (Exception e) {
        Log.e("Cannot read passkey login parameters", e);
        if (!silent) {
          UI.showToast(R.string.PasskeyInvalidResponse, Toast.LENGTH_SHORT);
        }
        done.run();
        return;
      }

      byte[] clientDataBytes = clientData.getBytes(StandardCharsets.UTF_8);
      PasskeyCredentials.get(context.context(), publicKey.toString(), U.computeSHA256(clientDataBytes, 0, clientDataBytes.length), origin, silent, cancellationSignal, authenticationJson -> {
        String credentialId;
        byte[] authenticatorData, signature, userHandle;
        try {
          JSONObject json = new JSONObject(authenticationJson);
          credentialId = json.getString("id");
          JSONObject assertion = json.getJSONObject("response");
          authenticatorData = Base64.decode(assertion.getString("authenticatorData"), Base64.URL_SAFE);
          signature = Base64.decode(assertion.getString("signature"), Base64.URL_SAFE);
          userHandle = Base64.decode(assertion.getString("userHandle"), Base64.URL_SAFE);
        } catch (Exception e) {
          Log.e("Cannot read passkey login response", e);
          UI.showToast(R.string.PasskeyInvalidResponse, Toast.LENGTH_SHORT);
          done.run();
          return;
        }
        String[] handle = new String(userHandle, StandardCharsets.UTF_8).split(":");
        long userId = handle.length == 2 ? StringUtils.parseLong(handle[1]) : 0;
        int existingAccountId = userId != 0 ? tdlib.context().hasAccountWithUserId(userId, tdlib.account().isDebug()) : TdlibAccount.NO_ID;
        if (existingAccountId != TdlibAccount.NO_ID) {
          tdlib.context().changePreferredAccountId(existingAccountId, TdlibManager.SWITCH_REASON_EXISTING_NUMBER, success -> done.run());
          return;
        }
        tdlib.send(new TdApi.CheckAuthenticationPasskey(credentialId, clientData, authenticatorData, signature, userHandle), ok -> done.run(), error -> {
          UI.showError(error);
          done.run();
        });
      }, failure -> {
        // An unreadable answer comes from a passkey the user picked, so it is explained even then.
        if (failure == FAILURE_INVALID) {
          UI.showToast(R.string.PasskeyInvalidResponse, Toast.LENGTH_SHORT);
        } else if (!silent && (failure == FAILURE_UNAVAILABLE || failure == FAILURE_REFUSED)) {
          showUnavailable(context, R.string.PasskeyUnsupportedTitle, R.string.PasskeyUnsupportedInfo);
        }
        done.run();
      });
    }), error -> {
      if (cancellationSignal.isCanceled()) {
        return;
      }
      if (!silent) {
        UI.showError(error);
      }
      done.run();
    }));
    return cancellationSignal::cancel;
  }

  private static void showUnavailable (ViewController<?> context, @StringRes int title, @StringRes int info) {
    if (!context.isDestroyed()) {
      context.openAlert(title, Lang.getMarkdownString(context, info), Lang.getOK(),
        (dialog, which) -> dialog.dismiss(), ViewController.ALERT_HAS_LINKS | ViewController.ALERT_NO_CANCEL);
    }
  }
}
