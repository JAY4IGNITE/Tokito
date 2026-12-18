package com.teamtokito.tokito.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.backup.BackupManager
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.security.Vault
import java.io.File

/**
 * Shown instead of the app when the vault key can no longer be opened (the Android Keystore key
 * was invalidated, e.g. after a lock-screen reset). The old data is unreadable at that point, so the
 * only way forward is a clean start; a cloud backup can be restored afterwards.
 */
@Composable
fun VaultRecoveryScreen(context: Context) {
    // Own theme and surface: the app theme needs the database, which is exactly what is broken here.
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Tokito can't unlock its data", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Your phone's security key for Tokito was reset, so the saved data on this phone can't be read any more. " +
                        "Start fresh, then restore your encrypted backup from Settings if you made one.",
                    modifier = Modifier.padding(vertical = 16.dp)
                )
                Button(onClick = { resetEverything(context); BackupManager.restartApp(context) }) { Text("Start fresh") }
            }
        }
    }
}

/** Deletes the unreadable vault, its keys and the database so the app can create new ones. */
fun resetEverything(context: Context) {
    Vault.reset(context)
    val db = context.getDatabasePath(AppDatabase.NAME)
    listOf(db, File(db.path + "-wal"), File(db.path + "-shm")).forEach { it.delete() }
}
