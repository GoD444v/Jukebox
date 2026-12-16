package jukebox.music.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * The single DataStore for the saved tab order.
 *
 * DataStore refuses to open the same file from two live instances, so
 * MainActivity and SettingsScreen must share this accessor instead of each
 * declaring their own [preferencesDataStore] delegate for "jukebox_nav".
 */
internal val Context.jukeboxNavDataStore: DataStore<Preferences> by preferencesDataStore(name = "jukebox_nav")
