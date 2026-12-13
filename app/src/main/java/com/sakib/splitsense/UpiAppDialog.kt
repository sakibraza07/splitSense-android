package com.sakib.splitsense

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.widget.Toast
private val upiApps = listOf(
    "Google Pay" to "com.google.android.apps.nbu.paisa.user",
    "PhonePe" to "com.phonepe.app",
    "Paytm" to "net.one97.paytm",
    "BHIM" to "in.org.npci.upiapp",
    "slice" to "indwin.c3.shareapp"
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
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Paste $upiId in your UPI app and pay ₹$amount. Then come back and tap \"I paid\".")
                // pre-fills the ID and amount, but some apps decline this for personal IDs
                Text(upiId)
                TextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("UPI ID", upiId))
                    Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                }) { Text("Copy UPI ID") }
                TextButton(onClick = {
                    val uri = Uri.parse("upi://pay").buildUpon()
                        .appendQueryParameter("pa", upiId)
                        .appendQueryParameter("pn", upiId.substringBefore("@"))
                        .appendQueryParameter("am", amount)
                        .appendQueryParameter("cu", "INR")
                        .build()
                    // the popup stays open, so copy and paste is still there if this fails
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Pay with"))
                }) { Text("Try direct payment") }
                Text("If it's declined, open your app below and paste the ID.")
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