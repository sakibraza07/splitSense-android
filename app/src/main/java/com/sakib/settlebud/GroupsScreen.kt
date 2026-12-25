package com.sakib.settlebud

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import java.math.BigDecimal
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun GroupsScreen(
    userId: Long,
    groups: List<Group>,
    onGroupsChange: (List<Group>) -> Unit,
    onOpen: (Long) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var newName by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showJoin by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var totals by remember { mutableStateOf<Pair<BigDecimal, BigDecimal>?>(null) }   // you get, you owe

    // add up my balance from every group
    LaunchedEffect(groups) {
        totals = null
        try {
            val mine = coroutineScope {
                groups.map { g ->
                    async {
                        Api.service.getBalances(g.id).find { it.userId == userId }?.netBalance ?: BigDecimal.ZERO
                    }
                }.awaitAll()
            }
            val gets = mine.filter { it.signum() > 0 }.fold(BigDecimal.ZERO, BigDecimal::add)
            val owes = mine.filter { it.signum() < 0 }.fold(BigDecimal.ZERO, BigDecimal::add).abs()
            totals = gets to owes
        } catch (e: HttpException) {
            if (e.code() == 401) onLogout()
        } catch (e: IOException) {
            // leave the totals blank rather than show a wrong number
        }
    }

    suspend fun request(block: suspend () -> Unit) {
        try {
            error = null
            block()
        } catch (e: HttpException) {
            if (e.code() == 401) onLogout()
            else error = runCatching {
                Gson().fromJson(e.response()?.errorBody()?.string(), ErrorResponse::class.java).error
            }.getOrNull() ?: "Something went wrong (${e.code()})"
        } catch (e: IOException) {
            error = "Can't reach the server"
        }
    }

    if (showJoin) {
        AlertDialog(
            onDismissRequest = { showJoin = false; joinCode = ""; error = null },
            title = { Text("Join a group") },
            text = {
                Column {
                    OutlinedTextField(
                        value = joinCode, onValueChange = { joinCode = it },
                        label = { Text("Invite code") }, singleLine = true
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = joinCode.isNotBlank(),
                    onClick = {
                        scope.launch {
                            request {
                                val joined = Api.service.joinGroup(JoinGroupRequest(joinCode.trim()))
                                onGroupsChange(groups.filter { it.id != joined.id } + joined)
                                joinCode = ""
                                showJoin = false
                            }
                        }
                    }
                ) { Text("Join") }
            },
            dismissButton = {
                TextButton(onClick = { showJoin = false; joinCode = ""; error = null }) { Text("Cancel") }
            }
        )
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Your groups", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { error = null; showJoin = true }) { Text("Join group") }
        }
        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("You get", totals?.first, MaterialTheme.colorScheme.primary),
                Triple("You owe", totals?.second, MaterialTheme.colorScheme.error)
            ).forEach { (label, amount, color) ->
                Card(Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(label, style = MaterialTheme.typography.bodySmall)
                        Text(
                            amount?.let { "₹" + it.toPlainString() } ?: "…",
                            style = MaterialTheme.typography.titleLarge,
                            color = color
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newName, onValueChange = { newName = it },
                label = { Text("New group name") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                enabled = newName.isNotBlank(),
                onClick = {
                    scope.launch {
                        request {
                            onGroupsChange(groups + Api.service.createGroup(CreateGroupRequest(newName.trim())))
                            newName = ""
                        }
                    }
                }
            ) { Text("Create") }
        }

        error?.takeIf { !showJoin }?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(16.dp))

        if (groups.isEmpty()) {
            Text(
                "No groups yet. Create one above or tap Join group.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(groups) { g ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(g.id) }) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(g.name, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(g.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${g.members.size} members",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}