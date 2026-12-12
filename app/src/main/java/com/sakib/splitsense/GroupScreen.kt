package com.sakib.splitsense

import android.content.Intent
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

    BackHandler(onBack = onBack)   // phone's back button returns to the list

    // runs a server call, then reloads the screen
    suspend fun request(action: suspend () -> Unit) {
        busy = true
        error = null
        try {
            action()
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

    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Text(group?.name ?: "Loading...", style = MaterialTheme.typography.headlineMedium)
        Text("Members: " + group?.members.orEmpty().joinToString { it.name })
        Button(
            enabled = !busy && group != null,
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
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        OutlinedTextField(
            value = memberEmail, onValueChange = { memberEmail = it },
            label = { Text("Add member by email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = !busy && memberEmail.isNotBlank(),
            onClick = {
                scope.launch {
                    request {
                        Api.service.addMember(groupId, AddMemberRequest(memberEmail.trim()))
                        memberEmail = ""
                    }
                }
            }
        ) { Text("Add member") }

        Spacer(Modifier.height(24.dp))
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

        Spacer(Modifier.height(24.dp))
        Text("Balances", style = MaterialTheme.typography.titleMedium)
        balances.forEach {
            val status = when (it.netBalance.signum()) {
                1 -> "gets back ₹${it.netBalance}"
                -1 -> "owes ₹${it.netBalance.abs()}"
                else -> "is settled"
            }
            Text("${it.userName} $status")
        }
        val mine = balances.find { it.userId == myId }?.netBalance
        if (mine != null && mine.signum() != 0) {
            // people on the opposite side: if I'm owed, those who owe (and vice versa)
            balances.filter { it.netBalance.signum() == -mine.signum() }.forEach { other ->
                val pay = mine.abs().min(other.netBalance.abs())
                val iOwe = mine.signum() < 0
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            request {
                                val from = if (iOwe) myId else other.userId
                                val to = if (iOwe) other.userId else myId
                                Api.service.createPayment(CreatePaymentRequest(groupId, from, to, pay))
                            }
                        }
                    }
                ) { Text(if (iOwe) "I paid ${other.userName} ₹$pay" else "${other.userName} paid me ₹$pay") }
            }
        }

        Spacer(Modifier.height(24.dp))
        PaymentHistory(payments)

        Spacer(Modifier.height(24.dp))
        Text("Expenses", style = MaterialTheme.typography.titleMedium)
        expenses.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${e.description}: ₹${e.amount}, paid by ${e.paidBy.name}", Modifier.weight(1f))
                TextButton(enabled = !busy, onClick = { toDelete = e }) { Text("Delete") }
            }
        }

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
    }
}