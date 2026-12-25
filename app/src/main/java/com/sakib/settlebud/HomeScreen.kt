package com.sakib.settlebud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import retrofit2.HttpException
import java.io.IOException

@Composable
fun HomeScreen(user: AuthResponse, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(0) }          // 0 = Groups, 1 = Profile
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var groups by remember { mutableStateOf(listOf<Group>()) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }

    // load groups at start, and again every time you come back from a group
    LaunchedEffect(openId) {
        if (openId == null) {
            try {
                groups = Api.service.getGroups()
            } catch (e: HttpException) {
                if (e.code() == 401) onLogout()
            } catch (e: IOException) {
            }
        }
    }

    // load my own photo once (a 404 just means no photo yet)
    LaunchedEffect(Unit) {
        AvatarCache.clear()   // start fresh, so other people's new photos show up
        try {
            val res = Api.service.getAvatar()
            val bytes = res.body()?.bytes()
            if (res.isSuccessful && bytes != null) {
                photo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                AvatarCache.set(user.userId, photo)
            } else if (res.code() == 404) {
                AvatarCache.set(user.userId, null)
            }
        } catch (e: Exception) {
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            if (openId == null) {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text("Groups") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                        label = { Text("Profile") }
                    )
                }
            }
        }
    ) { inner ->
        val body = Modifier.padding(inner)
        val id = openId
        when {
            id != null -> GroupScreen(
                id, user.userId,
                onBack = { openId = null },
                onLogout = onLogout,
                modifier = body
            )
            tab == 0 -> GroupsScreen(
                userId = user.userId,
                groups = groups,
                onGroupsChange = { groups = it },
                onOpen = { openId = it },
                onLogout = onLogout,
                modifier = body
            )
            else -> ProfileScreen(
                user = user,
                groups = groups,
                photo = photo,
                onPhotoChange = {
                    photo = it
                    AvatarCache.set(user.userId, it)
                },
                onLogout = onLogout,
                modifier = body
            )
        }
    }
}