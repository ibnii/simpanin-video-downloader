package com.downloader.app.data

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences

/** Without this, a damaged file makes every later save fail until the user clears the app's data. */
internal val startOverWhenCorrupt = ReplaceFileCorruptionHandler<Preferences> { emptyPreferences() }
