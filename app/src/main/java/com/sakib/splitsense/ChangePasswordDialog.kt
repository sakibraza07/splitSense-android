package com.sakib.splitsense

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
fun ChangePasswordDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val passwordOptions = KeyboardOptions(keyboardType = KeyboardType.Password)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change password") },
        text = {
            Column {
                OutlinedTextField(
                    value = current, onValueChange = { current = it },
                    label = { Text("Current password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = passwordOptions,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newPass, onValueChange = { newPass = it },
                    label = { Text("New password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = passwordOptions,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirm, onValueChange = { confirm = it },
                    label = { Text("Confirm new password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = passwordOptions,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && current.isNotBlank() && newPass.isNotBlank() && confirm.isNotBlank(),
                onClick = {
                    when {
                        newPass.length < 6 -> error = "New password must be at least 6 characters"
                        newPass != confirm -> error = "New passwords don't match"
                        newPass == current -> error = "New password must be different"
                        else -> scope.launch {
                            busy = true
                            error = null
                            try {
                                val res = Api.service.changePassword(ChangePasswordRequest(current, newPass))
                                if (res.isSuccessful) {
                                    onChanged()
                                } else {
                                    error = runCatching {
                                        Gson().fromJson(res.errorBody()?.string(), ErrorResponse::class.java).error
                                    }.getOrNull() ?: "Something went wrong (${res.code()})"
                                }
                            } catch (e: IOException) {
                                error = "Can't reach the server"
                            }
                            busy = false
                        }
                    }
                }
            ) { Text(if (busy) "Saving..." else "Change") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}