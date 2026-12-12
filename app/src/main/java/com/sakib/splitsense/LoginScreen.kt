package com.sakib.splitsense

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun LoginScreen(onLoggedIn: (AuthResponse) -> Unit, modifier: Modifier = Modifier) {
    var isRegister by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val canSubmit = !loading && email.isNotBlank() && password.isNotBlank() &&
            (!isRegister || name.isNotBlank())

    // Wake the server as soon as this screen opens
    LaunchedEffect(Unit) {
        try { Api.service.health() } catch (_: Exception) { }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            if (isRegister) "Create account" else "Log in to SplitSense",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(24.dp))

        if (isRegister) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Name") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )

        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                scope.launch {
                    loading = true
                    error = null
                    try {
                        val res = if (isRegister)
                            Api.service.register(RegisterRequest(name.trim(), email.trim(), password))
                        else
                            Api.service.login(LoginRequest(email.trim(), password))
                        onLoggedIn(res)
                    } catch (e: HttpException) {
                        error = readError(e)
                    } catch (e: IOException) {
                        error = "Can't reach the server. Check your internet and try again."
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(if (isRegister) "Sign up" else "Log in")
        }

        SlowLoadingNote(loading)

        TextButton(
            onClick = { isRegister = !isRegister; error = null },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(if (isRegister) "Already have an account? Log in" else "New here? Create an account")
        }
    }
}

// Shows a message if a request takes longer than 5 seconds
@Composable
fun SlowLoadingNote(isLoading: Boolean) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        slow = false
        if (isLoading) {
            delay(5000)
            slow = true
        }
    }
    if (isLoading && slow) {
        Spacer(Modifier.height(12.dp))
        Text("Waking up the server, this can take up to a minute…")
    }
}

private fun readError(e: HttpException): String {
    val fallback = "Something went wrong (${e.code()})"
    return try {
        val body = e.response()?.errorBody()?.string()
        Gson().fromJson(body, ErrorResponse::class.java)?.error ?: fallback
    } catch (_: Exception) {
        fallback
    }
}