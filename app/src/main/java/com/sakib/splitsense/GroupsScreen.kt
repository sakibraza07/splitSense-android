package com.sakib.splitsense

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun GroupsScreen(userName: String, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    var groups by remember { mutableStateOf(listOf<Group>()) }
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // runs a server call and handles its errors in one place
    suspend fun request(block: suspend () -> Unit) {
        try {
            error = null
            block()
        } catch (e: HttpException) {
            if (e.code() == 401) onLogout()   // token expired or invalid
            else error = "Something went wrong (${e.code()})"
        } catch (e: IOException) {
            error = "Can't reach the server"
        }
    }

    LaunchedEffect(Unit) { request { groups = Api.service.getGroups() } }

    Column(modifier.fillMaxSize().padding(24.dp)) {
        Text("Welcome, $userName!")
        TextButton(onClick = onLogout) { Text("Log out") }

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

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        LazyColumn {   // a scrolling list
            items(groups) { Text(it.name, Modifier.padding(vertical = 12.dp)) }
        }
    }
}