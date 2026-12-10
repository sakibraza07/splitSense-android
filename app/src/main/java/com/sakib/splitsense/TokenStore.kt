package com.sakib.splitsense

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "session")

class TokenStore(private val context: Context) {
    private val key = stringPreferencesKey("user")

    suspend fun save(user: AuthResponse) {
        context.dataStore.edit { it[key] = Gson().toJson(user) }
    }

    suspend fun load(): AuthResponse? =
        context.dataStore.data.first()[key]
            ?.let { Gson().fromJson(it, AuthResponse::class.java) }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}