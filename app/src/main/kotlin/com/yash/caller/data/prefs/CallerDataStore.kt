package com.yash.caller.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/** The single DataStore file shared by settings and app-lock preferences. */
internal val Context.callerDataStore: DataStore<Preferences> by preferencesDataStore(name = "caller_settings")
