@file:JvmName("PasskeyCredentials")

package tgx.flavor

import android.content.Context
import android.os.CancellationSignal
import me.vkryl.core.lambda.RunnableData
import me.vkryl.core.lambda.RunnableInt

// androidx.credentials needs minSdk 23, and passkeys need API 34 anyway, so these flavors have none.

fun isAvailable(context: Context): Boolean = false

fun openSettings(context: Context) {
  error("Unsupported")
}

fun create(
  context: Context,
  requestJson: String,
  clientDataHash: ByteArray,
  origin: String,
  onSuccess: RunnableData<String>,
  onFailure: RunnableInt
) {
  error("Unsupported")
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
  error("Unsupported")
}
