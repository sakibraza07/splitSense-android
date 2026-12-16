package com.sakib.splitsense

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// remembers photos already downloaded, so each one is fetched only once
object AvatarCache {
    val photos = mutableStateMapOf<Long, Bitmap?>()   // key present with null = "has no photo"
    private val loading = mutableSetOf<Long>()

    suspend fun load(userId: Long) {
        if (photos.containsKey(userId) || !loading.add(userId)) return
        try {
            val res = Api.service.getUserAvatar(userId)
            val bytes = if (res.isSuccessful) res.body()?.bytes() else null
            photos[userId] = bytes?.let {
                withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
        } catch (e: Exception) {
            // network problem: leave it unset so it tries again next time
        } finally {
            loading.remove(userId)
        }
    }

    fun set(userId: Long, photo: Bitmap?) { photos[userId] = photo }
    fun clear() { photos.clear() }
}

@Composable
fun UserAvatar(userId: Long, name: String, size: Dp, modifier: Modifier = Modifier) {
    LaunchedEffect(userId) { AvatarCache.load(userId) }
    Avatar(name, size, modifier, photo = AvatarCache.photos[userId])
}