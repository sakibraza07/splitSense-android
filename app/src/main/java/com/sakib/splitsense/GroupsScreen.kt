package com.sakib.splitsense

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
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun GroupsScreen(
    groups: List<Group>,
    onGroupsChange: (List<Group>) -> Unit,
    onOpen: (Long) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var newName by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text("Your groups", style = MaterialTheme.typography.headlineMedium)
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

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = joinCode, onValueChange = { joinCode = it },
                label = { Text("Invite code") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                enabled = joinCode.isNotBlank(),
                onClick = {
                    scope.launch {
                        request {
                            val joined = Api.service.joinGroup(JoinGroupRequest(joinCode.trim()))
                            onGroupsChange(groups.filter { it.id != joined.id } + joined)
                            joinCode = ""
                        }
                    }
                }
            ) { Text("Join") }
        }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(16.dp))

        if (groups.isEmpty()) {
            Text(
                "No groups yet. Create one above or join with an invite code.",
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