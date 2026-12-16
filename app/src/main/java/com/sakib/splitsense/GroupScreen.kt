package com.sakib.splitsense

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.math.BigDecimal

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
fun GroupScreen(groupId: Long, myId: Long, onBack: () -> Unit, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    var group by remember { mutableStateOf<Group?>(null) }
    var expenses by remember { mutableStateOf(listOf<Expense>()) }
    var balances by remember { mutableStateOf(listOf<Balance>()) }
    var description by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var excluded by remember { mutableStateOf(setOf<Long>()) }   // unticked people
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var toDelete by remember { mutableStateOf<Expense?>(null) }
    var payments by remember { mutableStateOf(listOf<PaymentItem>()) }

    var payWith by remember { mutableStateOf<Pair<String, String>?>(null) }   // copied UPI ID and amount
    var confirmDeleteGroup by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)   // phone's back button returns to the list

    // runs a server call, then reloads the screen
    suspend fun request(action: suspend () -> Unit) {
        busy = true
        error = null
        try {
            action()
            if (deleted) {          // nothing left to reload
                onBack()
                return
            }
            group = Api.service.getGroup(groupId)
            expenses = Api.service.getExpenses(groupId)
            balances = Api.service.getBalances(groupId)
            payments = Api.service.getPayments(groupId)
        } catch (e: HttpException) {
            if (e.code() == 401) onLogout()
            else {
                // show the server's own message if it sent one
                val body = e.response()?.errorBody()?.string()
                error = runCatching { Gson().fromJson(body, ErrorResponse::class.java).error }.getOrNull()
                    ?: "Something went wrong (${e.code()})"
            }
        } catch (e: IOException) {
            error = "Can't reach the server"
        } finally {
            busy = false
        }
    }

    LaunchedEffect(groupId) { request {} }
    LaunchedEffect(error) {   // pop-up message, visible wherever you've scrolled
        error?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    val members = group?.members.orEmpty().filter { !it.deleted }
    val deletedIds = group?.members.orEmpty().filter { it.deleted }.map { it.id }.toSet()

    // who pays whom: match the biggest debts with the biggest credits,
    // so the amounts never add up to more than anyone owes
    val owers = balances.filter { it.netBalance.signum() < 0 }.sortedBy { it.netBalance }
    val getters = balances.filter { it.netBalance.signum() > 0 }.sortedByDescending { it.netBalance }
    val left = getters.map { it.netBalance }.toMutableList()
    val transfers = mutableListOf<Triple<Balance, Balance, BigDecimal>>()
    var gi = 0
    owers.forEach { from ->
        var debt = from.netBalance.abs()
        while (debt.signum() > 0 && gi < getters.size) {
            val to = getters[gi]
            val pay = debt.min(left[gi])
            debt -= pay
            left[gi] = left[gi] - pay
            if (left[gi].signum() == 0) gi++
            transfers.add(Triple(from, to, pay))
        }
    }
    val myTransfers = transfers.filter { it.first.userId == myId || it.second.userId == myId }

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---------- Header ----------
        Column {
            TextButton(onClick = onBack) { Text("← Back") }
            Text(group?.name ?: "Loading...", style = MaterialTheme.typography.headlineMedium)
            if (group != null) {
                Text(
                    "${members.size} members",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        // ---------- Balances ----------
        SectionCard("Balances") {
            if (balances.isEmpty()) {
                Text("Nothing to show yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // a deleted account that is already settled has nothing left to show
            balances.filter { !(it.userId in deletedIds && it.netBalance.signum() == 0) }.forEach { b ->
                val (label, tint) = when (b.netBalance.signum()) {
                    1 -> "gets ₹${b.netBalance}" to MaterialTheme.colorScheme.primary
                    -1 -> "owes ₹${b.netBalance.abs()}" to MaterialTheme.colorScheme.error
                    else -> "settled" to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(b.userId, b.userName, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        b.userName + if (b.userId == myId) " (you)" else "",
                        Modifier.weight(1f)
                    )
                    Text(label, color = tint, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // ---------- Settle up (only what involves you) ----------
        if (myTransfers.isNotEmpty()) {
            SectionCard("Settle up") {
                myTransfers.forEach { (from, to, pay) ->
                    val iPay = from.userId == myId
                    val other = if (iPay) to else from

                    if (other.userId in deletedIds) {
                        // the other person deleted their account, so nobody can be paid: just clear it
                        Text(
                            if (iPay) "You owe a deleted account ₹$pay" else "A deleted account owes you ₹$pay",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "That account no longer exists. Clearing removes this balance from the group.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    request {
                                        Api.service.createPayment(
                                            CreatePaymentRequest(groupId, from.userId, to.userId, pay)
                                        )
                                    }
                                }
                            }
                        ) { Text("Clear ₹$pay") }
                    } else {
                        Text(
                            if (iPay) "You owe ${to.userName} ₹$pay" else "${from.userName} owes you ₹$pay",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Button(
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    request {
                                        Api.service.createPayment(
                                            CreatePaymentRequest(groupId, from.userId, to.userId, pay)
                                        )
                                    }
                                }
                            }
                        ) {
                            Text(
                                if (iPay) "I paid ${to.userName} ₹$pay"
                                else "${from.userName} paid me ₹$pay"
                            )
                        }
                        // only the person receiving the money can remind
                        if (to.userId == myId) {
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Hi ${from.userName}, a reminder that you owe me ₹$pay in \"${group?.name}\" on SplitSense." +
                                                    (group?.members?.find { it.id == myId }?.upiId
                                                        ?.let { "\nMy UPI ID: $it" } ?: "")
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(send, "Send reminder"))
                                }
                            ) { Text("Remind ${from.userName}") }
                        }
                        // the person paying gets the other person's UPI ID
                        val upiId = group?.members?.find { it.id == to.userId }?.upiId
                        if (iPay && upiId != null) {
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("UPI ID", upiId))
                                    payWith = upiId to pay.toPlainString()
                                }
                            ) { Text("Pay with UPI") }
                        }
                    }
                }
            }
        }

        // ---------- Add expense ----------
        SectionCard("Add an expense") {
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                label = { Text("What was it for?") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amount, onValueChange = { amount = it },
                label = { Text("Amount you paid (₹)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            // money must be above 0 with at most 2 decimal places
            val value = amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 && it.scale() in 0..2 }

            Text(
                "Split between",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            members.forEach { m ->
                val ticked = m.id !in excluded
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { excluded = if (ticked) excluded + m.id else excluded - m.id }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = ticked, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    Text(m.name)
                }
            }
            val sharers = members.map { it.id }.filter { it !in excluded }

            Button(
                enabled = !busy && description.isNotBlank() && value != null && sharers.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        request {
                            Api.service.createExpense(
                                CreateExpenseRequest(groupId, description.trim(), value!!, myId, sharers)
                            )
                            description = ""
                            amount = ""
                            excluded = emptySet()
                        }
                    }
                }
            ) { Text("Add expense") }
        }

        // ---------- Expenses ----------
        SectionCard("Expenses") {
            if (expenses.isEmpty() && !busy) {
                Text(
                    "No expenses yet. Add your first one above.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            expenses.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.description, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Paid by ${e.paidBy.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("₹${e.amount}", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            enabled = !busy,
                            onClick = { toDelete = e },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        // ---------- Payment history ----------
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                PaymentHistory(payments)
            }
        }

        // ---------- Members ----------
        SectionCard("Members") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                members.forEach { UserAvatar(it.id, it.name, 44.dp) }
            }
            Text(
                members.joinToString { it.name },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                enabled = !busy && group != null,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        request {
                            val code = Api.service.getInvite(groupId).code
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Join my group \"${group?.name}\" on SplitSense. Invite code: $code"
                                )
                            }
                            context.startActivity(Intent.createChooser(send, "Share invite"))
                        }
                    }
                }
            ) { Text("Share invite") }
        }

        // ---------- Your UPI ID ----------
        SectionCard("Your UPI ID") {
            val savedUpi = group?.members?.find { it.id == myId }?.upiId.orEmpty()
            var myUpi by remember(savedUpi) { mutableStateOf(savedUpi) }
            OutlinedTextField(
                value = myUpi, onValueChange = { myUpi = it },
                label = { Text("So friends can pay you") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                enabled = !busy && myUpi.trim() != savedUpi &&
                        myUpi.trim().matches(Regex("^[a-zA-Z0-9._-]+@[a-zA-Z][a-zA-Z0-9]*$")),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch { request { Api.service.saveUpi(UpiRequest(myUpi.trim())) } }
                }
            ) { Text("Save UPI ID") }
        }

        // only the person who created the group sees this
        if (group?.createdBy?.id == myId) {
            TextButton(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = { confirmDeleteGroup = true }
            ) {
                Text("Delete group", color = MaterialTheme.colorScheme.error)
            }
        }

        // ---------- Pop-ups ----------
        payWith?.let { (id, amt) -> UpiAppDialog(id, amt) { payWith = null } }

        toDelete?.let { e ->
            AlertDialog(
                onDismissRequest = { toDelete = null },
                title = { Text("Delete expense?") },
                text = { Text("${e.description}: ₹${e.amount}") },
                confirmButton = {
                    TextButton(onClick = {
                        toDelete = null
                        scope.launch {
                            request {
                                val res = Api.service.deleteExpense(e.id)
                                if (!res.isSuccessful) throw HttpException(res)
                            }
                        }
                    }) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { toDelete = null }) { Text("Cancel") }
                }
            )
        }

        if (confirmDeleteGroup) {
            val unpaid = balances.any { it.netBalance.signum() != 0 }
            AlertDialog(
                onDismissRequest = { confirmDeleteGroup = false },
                title = { Text("Delete group?") },
                text = {
                    Text(
                        (if (unpaid) "Some people still owe money. " else "") +
                                "All expenses and payments will be deleted for everyone."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteGroup = false
                        scope.launch {
                            request {
                                val res = Api.service.deleteGroup(groupId)
                                if (!res.isSuccessful) throw HttpException(res)
                                deleted = true
                            }
                        }
                    }) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteGroup = false }) { Text("Cancel") }
                }
            )
        }
    }
}