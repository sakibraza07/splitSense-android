package com.sakib.splitsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.sakib.splitsense.ui.theme.SplitSenseTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SplitSenseTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Greeting(
                        name = "Android",
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    var result by remember { mutableStateOf("Calling backend...") }
    LaunchedEffect(Unit) {
        result = try {
            val res = Api.service.login(LoginRequest("test@splitsense.com", "test1234"))
            "Logged in as ${res.name} (id ${res.userId})"
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
    Text(text = result, modifier = modifier)
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    SplitSenseTheme {
        Greeting("Android")
    }
}