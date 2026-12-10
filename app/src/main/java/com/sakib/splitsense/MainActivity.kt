package com.sakib.splitsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.sakib.splitsense.ui.theme.SplitSenseTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val tokenStore = TokenStore(applicationContext)
        setContent {
            SplitSenseTheme {
                var user by remember { mutableStateOf<AuthResponse?>(null) }
                var checking by remember { mutableStateOf(true) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    user = tokenStore.load()
                    checking = false
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    val current = user
                    val padded = Modifier.padding(innerPadding)
                    when {
                        checking -> {}
                        current == null -> LoginScreen(
                            onLoggedIn = { res ->
                                scope.launch {
                                    tokenStore.save(res)
                                    user = res
                                }
                            },
                            modifier = padded
                        )
                        else -> {
                            Api.token = current.token
                            GroupsScreen(
                                userName = current.name,
                                userId = current.userId,
                                onLogout = {
                                    scope.launch {
                                        tokenStore.clear()
                                        Api.token = null
                                        user = null
                                    }
                                },
                                modifier = padded
                            )
                        }
                    }
                }
            }
        }
    }
}