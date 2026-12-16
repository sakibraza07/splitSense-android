package com.sakib.splitsense

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier, photo: Bitmap? = null) {
    if (photo != null) {
        Image(
            bitmap = photo.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape)
        )
    } else {
        Box(
            modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                name.trim().take(1).uppercase(),
                fontSize = (size.value / 2.5f).sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun ProfileScreen(
    user: AuthResponse,
    groups: List<Group>,
    photo: Bitmap?,
    onPhotoChange: (Bitmap?) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var changePw by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                photoBusy = true
                try {
                    val bytes = withContext(Dispatchers.IO) { prepareAvatar(context, uri) }
                    if (bytes == null) {
                        Toast.makeText(context, "Couldn't read that photo", Toast.LENGTH_SHORT).show()
                    } else {
                        val res = Api.service.uploadAvatar(avatarBody(bytes))
                        if (res.isSuccessful) {
                            onPhotoChange(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                        } else {
                            Toast.makeText(context, "Upload failed (${res.code()})", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: IOException) {
                    Toast.makeText(context, "Can't reach the server", Toast.LENGTH_SHORT).show()
                }
                photoBusy = false
            }
        }
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Avatar(
                    user.name, 96.dp, photo = photo,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !photoBusy) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                )
                TextButton(
                    enabled = !photoBusy,
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Text(if (photoBusy) "Uploading..." else if (photo == null) "Add photo" else "Change photo")
                }
                if (photo != null) {
                    TextButton(
                        enabled = !photoBusy,
                        onClick = {
                            scope.launch {
                                try {
                                    if (Api.service.deleteAvatar().isSuccessful) onPhotoChange(null)
                                } catch (e: IOException) {
                                    Toast.makeText(context, "Can't reach the server", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) { Text("Remove photo", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.height(4.dp))
                Text(user.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    user.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Text("My groups (${groups.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (groups.isEmpty()) {
            item {
                Text(
                    "You are not in any group yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(groups) { g ->
            val owner = g.createdBy?.id == user.userId
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${g.members.size} members",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (owner) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            if (owner) "Owner" else "Member",
                            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { changePw = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Change password")
                }
                OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                    Text("Log out")
                }
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete account", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (confirmDelete) {
        DeleteAccountDialog(onDismiss = { confirmDelete = false }, onDeleted = onLogout)
    }
    if (changePw) {
        ChangePasswordDialog(
            onDismiss = { changePw = false },
            onChanged = {
                changePw = false
                Toast.makeText(context, "Password changed", Toast.LENGTH_SHORT).show()
            }
        )
    }
}