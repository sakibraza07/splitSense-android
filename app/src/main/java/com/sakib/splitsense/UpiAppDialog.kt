package com.sakib.splitsense

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val upiApps = listOf(
    "Google Pay" to "com.google.android.apps.nbu.paisa.user",
    "PhonePe" to "com.phonepe.app",
    "Paytm" to "net.one97.paytm",
    "BHIM" to "in.org.npci.upiapp"
)

@Composable
fun UpiAppDialog(upiId: String, amount: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val installed = upiApps.mapNotNull { (name, pkg) ->
        context.packageManager.getLaunchIntentForPackage(pkg)?.let { name to it }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("UPI ID copied") },
        text = {
            Column {
                Text("Paste $upiId in your UPI app and pay ₹$amount. Then come back and tap \"I paid\".")
                if (installed.isEmpty()) Text("No UPI app found on this phone.")
                installed.forEach { (name, intent) ->
                    TextButton(onClick = {
                        onClose()
                        context.startActivity(intent)
                    }) { Text("Open $name") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}