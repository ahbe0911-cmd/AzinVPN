package org.azin.vpn.ui

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.uiStore by preferencesDataStore("azin_ui")
enum class ThemeChoice { SYSTEM, LIGHT, DARK }
data class UiPrefs(val theme: ThemeChoice = ThemeChoice.SYSTEM, val introduced: Boolean = false, val selected: String? = null)
@Singleton class UiPreferences @Inject constructor(@ApplicationContext private val context: Context) {
    private val theme = stringPreferencesKey("theme")
    private val introduced = booleanPreferencesKey("introduced")
    private val server = stringPreferencesKey("selected_server")
    val values = context.uiStore.data.map { p -> UiPrefs(ThemeChoice.entries.firstOrNull { it.name == p[theme] } ?: ThemeChoice.SYSTEM, p[introduced] ?: false, p[server]) }
    suspend fun setTheme(value: ThemeChoice) { context.uiStore.edit { it[theme] = value.name } }
    suspend fun finishIntro() { context.uiStore.edit { it[introduced] = true } }
    suspend fun select(id: String) { context.uiStore.edit { it[server] = id } }
}
