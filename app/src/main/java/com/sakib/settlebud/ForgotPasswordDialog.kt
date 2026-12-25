package com.sakib.settlebud

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
fun ForgotPasswordDialog(startEmail: String, onDismiss: () -> Unit) {
    var email by remember { mutableStateOf(startEmail) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(1) }      // 1 = email, 2 = code, 3 = done
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() = scope.launch {
        busy = true
        error = null
        try {
            val res = if (step == 1) Api.service.forgotPassword(ForgotRequest(email.trim()))
            else Api.service.resetPassword(ResetRequest(email.trim(), code.trim(), password))
            if (res.isSuccessful) step++
            else error = if (step == 1) "Check the email address and try again"
            else "Wrong or expired code"
        } catch (e: IOException) {
            error = "Can't reach the server"
        } finally {
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step == 1) {
                    OutlinedTextField(
                        value = email, onValueChange = { email = it },
                        label = { Text("Email") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                } else if (step == 2) {
                    Text("If that email has an account, we sent it a code. Check spam too.")
                    OutlinedTextField(
                        value = code, onValueChange = { code = it },
                        label = { Text("6-digit code") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = password, onValueChange = { password = it },
                        label = { Text("New password (8+ characters)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                } else {
                    Text("Password changed. Log in with your new password.")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && when (step) {
                    1 -> email.isNotBlank()
                    2 -> code.trim().length == 6 && password.length in 8..72
                    else -> true
                },
                onClick = { if (step == 3) onDismiss() else submit() }
            ) { Text(when (step) { 1 -> "Send code"; 2 -> "Change password"; else -> "OK" }) }
        },
        dismissButton = { if (step < 3) TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
