@file:JvmName("PasskeyCredentials")

package tgx.flavor

import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.credentials.CreateCredentialResponse
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialInterruptedException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import me.vkryl.core.lambda.RunnableData
import me.vkryl.core.lambda.RunnableInt
import moe.kirao.mgx.utils.PasskeyUtils
import org.thunderdog.challegram.Log

fun isAvailable(context: Context): Boolean =
  Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
    context.getSystemService(android.credentials.CredentialManager::class.java) != null

fun openSettings(context: Context) {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    try {
      CredentialManager.create(context).createSettingsPendingIntent().send()
    } catch (e: PendingIntent.CanceledException) {
      Log.e("Cannot open credential provider settings", e)
    }
  }
}

fun create(
  context: Context,
  requestJson: String,
  clientDataHash: ByteArray,
  origin: String,
  onSuccess: RunnableData<String>,
  onFailure: RunnableInt
) {
  val request = try {
    CreatePublicKeyCredentialRequest(requestJson = requestJson, clientDataHash = clientDataHash, origin = origin)
  } catch (e: IllegalArgumentException) {
    Log.e("Passkey registration parameters rejected", e)
    onFailure.runWithInt(PasskeyUtils.FAILURE_INVALID)
    return
  }
  CredentialManager.create(context).createCredentialAsync(context, request, null, ContextCompat.getMainExecutor(context),
    object : CredentialManagerCallback<CreateCredentialResponse, CreateCredentialException> {
      override fun onResult(result: CreateCredentialResponse) {
        if (result is CreatePublicKeyCredentialResponse) {
          onSuccess.runWithData(result.registrationResponseJson)
        } else {
          onFailure.runWithInt(PasskeyUtils.FAILURE_INVALID)
        }
      }

      override fun onError(e: CreateCredentialException) {
        onFailure.runWithInt(when {
          e is CreateCredentialCancellationException || e is CreateCredentialInterruptedException -> PasskeyUtils.FAILURE_CANCELLED
          e is CreateCredentialNoCreateOptionException -> PasskeyUtils.FAILURE_UNAVAILABLE
          e is CreatePublicKeyCredentialDomException && e.domError is InvalidStateError -> PasskeyUtils.FAILURE_EXISTS
          // WebAuthn reports a dismissed or timed out prompt this way; a refused origin is a SecurityError.
          else -> {
            Log.e("Passkey creation refused: %s", e, e.type)
            PasskeyUtils.FAILURE_REFUSED
          }
        })
      }
    })
}

fun get(
  context: Context,
  requestJson: String,
  clientDataHash: ByteArray,
  origin: String,
  immediateOnly: Boolean,
  cancellationSignal: CancellationSignal,
  onSuccess: RunnableData<String>,
  onFailure: RunnableInt
) {
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(GetPublicKeyCredentialOption(requestJson, clientDataHash))
    .setOrigin(origin)
    .setPreferImmediatelyAvailableCredentials(immediateOnly)
    .build()
  CredentialManager.create(context).getCredentialAsync(context, request, cancellationSignal, ContextCompat.getMainExecutor(context),
    object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
      override fun onResult(result: GetCredentialResponse) {
        val credential = result.credential
        if (credential is PublicKeyCredential) {
          onSuccess.runWithData(credential.authenticationResponseJson)
        } else {
          onFailure.runWithInt(PasskeyUtils.FAILURE_INVALID)
        }
      }

      override fun onError(e: GetCredentialException) {
        onFailure.runWithInt(when {
          e is GetCredentialCancellationException || e is GetCredentialInterruptedException -> PasskeyUtils.FAILURE_CANCELLED
          e is NoCredentialException -> PasskeyUtils.FAILURE_UNAVAILABLE
          e is GetPublicKeyCredentialDomException && e.domError is NotAllowedError -> PasskeyUtils.FAILURE_CANCELLED
          else -> {
            Log.e("Passkey login refused: %s", e, e.type)
            PasskeyUtils.FAILURE_REFUSED
          }
        })
      }
    })
}
