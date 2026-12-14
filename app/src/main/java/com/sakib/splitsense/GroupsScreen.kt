package com.sakib.splitsense

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun GroupsScreen(userName: String, userId: Long, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    var groups by remember { mutableStateOf(listOf<Group>()) }
    var newName by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<Long?>(null) }   // which group is open
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    openId?.let { id ->
        GroupScreen(id, userId, onBack = { openId = null }, onLogout = onLogout, modifier = modifier)
        return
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

    LaunchedEffect(Unit) { request { groups = Api.service.getGroups() } }

    Column(modifier.fillMaxSize().padding(24.dp)) {
        Text("Welcome, $userName! Your user ID is $userId")
        Row {
            TextButton(onClick = onLogout) { Text("Log out") }
            TextButton(onClick = { confirmDelete = true }) {
                Text("Delete account", color = MaterialTheme.colorScheme.error)
            }
        }
        if (confirmDelete) {
            DeleteAccountDialog(onDismiss = { confirmDelete = false }, onDeleted = onLogout)
        }

        OutlinedTextField(
            value = newName, onValueChange = { newName = it },
            label = { Text("New group name") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = newName.isNotBlank(),
            onClick = {
                scope.launch {
                    request {
                        groups = groups + Api.service.createGroup(CreateGroupRequest(newName.trim()))
                        newName = ""
                    }
                }
            }
        ) { Text("Create group") }

        OutlinedTextField(
            value = joinCode, onValueChange = { joinCode = it },
            label = { Text("Invite code") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = joinCode.isNotBlank(),
            onClick = {
                scope.launch {
                    request {
                        val joined = Api.service.joinGroup(JoinGroupRequest(joinCode.trim()))
                        groups = groups.filter { it.id != joined.id } + joined  // no duplicates
                        joinCode = ""
                    }
                }
            }
        ) { Text("Join group") }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        LazyColumn {
            items(groups) {
                Text(it.name, Modifier.fillMaxWidth().clickable { openId = it.id }.padding(vertical = 12.dp))
            }
        }
    }
}