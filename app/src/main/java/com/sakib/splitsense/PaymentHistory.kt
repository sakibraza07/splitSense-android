package com.sakib.splitsense

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter

// Render's clock is in UTC, so convert to the phone's time zone
private fun formatPaidAt(raw: String): String =
    LocalDateTime.parse(raw)
        .atZone(ZoneOffset.UTC)
        .withZoneSameInstant(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))

@Composable
fun PaymentHistory(payments: List<PaymentItem>) {
    Column(Modifier.fillMaxWidth()) {
        Text("Payment history", style = MaterialTheme.typography.titleMedium)

        if (payments.isEmpty()) {
            Text("No payments yet")
        }

        payments.sortedByDescending { it.id }.forEach { p ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${p.fromUser.name} paid ${p.toUser.name} ₹${p.amount.toPlainString()}")
                Text(formatPaidAt(p.paidAt), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}