package com.sakib.splitsense

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun GroupScreen(groupId: Long, myId: Long, onBack: () -> Unit, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    var group by remember { mutableStateOf<Group?>(null) }
    var expenses by remember { mutableStateOf(listOf<Expense>()) }
    var balances by remember { mutableStateOf(listOf<Balance>()) }
    var description by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var memberEmail by remember { mutableStateOf("") }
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

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ---------- Header ----------
        TextButton(onClick = onBack) { Text("Back") }
        Text(group?.name ?: "Loading...", style = MaterialTheme.typography.headlineMedium)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        // ---------- Balances ----------
        Text("Balances", style = MaterialTheme.typography.titleMedium)
        balances.forEach {
            val status = when (it.netBalance.signum()) {
                1 -> "gets back ₹${it.netBalance}"
                -1 -> "owes ₹${it.netBalance.abs()}"
                else -> "is settled"
            }
            Text(
                "${it.userName} $status",
                color = when (it.netBalance.signum()) {
                    1 -> MaterialTheme.colorScheme.primary
                    -1 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
        // who pays whom: match the biggest debts with the biggest credits,
        // so the amounts never add up to more than anyone owes
        val owers = balances.filter { it.netBalance.signum() < 0 }.sortedBy { it.netBalance }
        val getters = balances.filter { it.netBalance.signum() > 0 }.sortedByDescending { it.netBalance }
        val left = getters.map { it.netBalance }.toMutableList()
        var i = 0
        owers.forEach { from ->
            var debt = from.netBalance.abs()
            while (debt.signum() > 0 && i < getters.size) {
                val to = getters[i]
                val pay = debt.min(left[i])
                debt -= pay
                left[i] = left[i] - pay
                if (left[i].signum() == 0) i++

                if (from.userId == myId || to.userId == myId) {
                    Column(Modifier.fillMaxWidth()) {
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
                                if (from.userId == myId) "I paid ${to.userName} ₹$pay"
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
                        if (from.userId == myId && upiId != null) {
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
        HorizontalDivider()
        Text("Add an expense", style = MaterialTheme.typography.titleMedium)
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

        Text("Split between:")
        val members = group?.members.orEmpty()
        members.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = m.id !in excluded,
                    onCheckedChange = { ticked ->
                        excluded = if (ticked) excluded - m.id else excluded + m.id
                    }
                )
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

        // ---------- Expenses ----------
        HorizontalDivider()
        Text("Expenses", style = MaterialTheme.typography.titleMedium)
        if (expenses.isEmpty() && !busy) Text("No expenses yet. Add your first one above.")
        expenses.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${e.description}: ₹${e.amount}, paid by ${e.paidBy.name}", Modifier.weight(1f))
                TextButton(enabled = !busy, onClick = { toDelete = e }) { Text("Delete") }
            }
        }

        // ---------- Payment history ----------
        HorizontalDivider()
        PaymentHistory(payments)

        // ---------- Members ----------
        HorizontalDivider()
        Text("Members", style = MaterialTheme.typography.titleMedium)
        Text(group?.members.orEmpty().joinToString { it.name })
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
        OutlinedTextField(
            value = memberEmail, onValueChange = { memberEmail = it },
            label = { Text("Add member by email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            enabled = !busy && memberEmail.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    request {
                        Api.service.addMember(groupId, AddMemberRequest(memberEmail.trim()))
                        memberEmail = ""
                    }
                }
            }
        ) { Text("Add member") }

        // ---------- Your UPI ID ----------
        HorizontalDivider()
        val savedUpi = group?.members?.find { it.id == myId }?.upiId.orEmpty()
        var myUpi by remember(savedUpi) { mutableStateOf(savedUpi) }
        OutlinedTextField(
            value = myUpi, onValueChange = { myUpi = it },
            label = { Text("Your UPI ID, so friends can pay you") }, singleLine = true,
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

        // only the person who created the group sees this
        if (group?.createdBy?.id == myId) {
            HorizontalDivider()
            TextButton(enabled = !busy, onClick = { confirmDeleteGroup = true }) {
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