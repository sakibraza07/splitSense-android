package com.sakib.settlebud

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var showForgot by remember { mutableStateOf(false) }
    if (showForgot) ForgotPasswordDialog(email, onDismiss = { showForgot = false })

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
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.logo_buddies),
            contentDescription = "settleBud logo",
            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(24.dp))
        )
        Spacer(Modifier.height(16.dp))
        Text("settleBud", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            "Split bills with friends, without the awkward math",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))

        Text(
            if (isRegister) "Create account" else "Log in",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.height(16.dp))

        if (isRegister) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password") }, singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) {
                    Text(if (showPassword) "Hide" else "Show")
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (!isRegister) {
            TextButton(onClick = { showForgot = true }, modifier = Modifier.align(Alignment.End)) {
                Text("Forgot password?")
            }
        }

        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.Start))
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
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(if (isRegister) "Sign up" else "Log in")
        }

        SlowLoadingNote(loading)

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { isRegister = !isRegister; error = null }) {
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
        Text(
            "Waking up the server, this can take up to a minute…",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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