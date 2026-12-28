package com.moneybalancer.app.ui.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.MoneyActions
import com.moneybalancer.app.R
import com.moneybalancer.app.backup.Backup
import com.moneybalancer.app.backup.NotABackup
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Daily backups to a folder of the user's choice, bringing one back, and a table for a spreadsheet. */
@Composable
internal fun BackupPanel(settings: AppSettings, actions: MoneyActions) {
    val scope = rememberCoroutineScope()
    val feel = LocalFeel.current
    var opened by remember { mutableStateOf<Backup?>(null) }
    var message by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun tell(worked: Boolean, title: String, text: String) {
        feel(if (worked) Touch.SAVED else Touch.ERROR)
        message = title to text
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder != null) scope.launch {
            if (actions.chooseBackupFolder(folder)) tell(true, "Backup is on", "The first one is in the folder now. A new one follows every day, and the last seven are kept.")
            else tell(false, "That folder can't be used", "Choose another one, such as Documents.")
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch {
            try {
                opened = actions.openBackup(file)
            } catch (e: NotABackup) {
                tell(false, "This can't be restored", e.message.orEmpty())
            }
        }
    }
    val newTable = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { file ->
        if (file != null) scope.launch {
            if (actions.writeTable(file)) tell(true, "Table saved", "Open it with Excel or Google Sheets.")
            else tell(false, "The table couldn't be saved", "Try another folder.")
        }
    }
    /** A few phones come without a file picker. */
    fun launch(open: () -> Unit) = try {
        open()
    } catch (_: ActivityNotFoundException) {
        tell(false, "No file picker", "This phone has no app for choosing files.")
    }

    val hasFolder = settings.backupFolder != null
    Panel {
        SettingRow(
            R.drawable.ic_folder, "Daily backup",
            when {
                !hasFolder -> "Off. Choose a folder to turn it on."
                settings.backupFailed -> "The last one failed. Tap to choose the folder again."
                else -> "On, in the folder you chose. Tap to change it."
            },
        ) { launch { pickFolder.launch(null) } }
        SettingRow(
            R.drawable.ic_sync, "Back up now",
            if (settings.lastBackup == 0L) "No backup yet" else "Last one: ${whenLabel(settings.lastBackup)}", enabled = hasFolder,
        ) {
            scope.launch {
                if (actions.backUpNow()) feel(Touch.SAVED)
                else tell(false, "The backup failed", "The folder may be gone or full. Choose it again under Daily backup.")
            }
        }
        SettingRow(R.drawable.ic_settings_backup_restore, "Restore a backup", "Shows what is in it before anything changes") {
            launch { pickFile.launch(arrayOf("text/*", "application/octet-stream")) }
        }
        SettingRow(R.drawable.ic_table_view, "Save as a table", "All entries as a file for Excel or Google Sheets") {
            launch { newTable.launch("Money Balancer ${LocalDate.now()}.csv") }
        }
    }

    opened?.let { backup ->
        fun restore(replace: Boolean) {
            opened = null
            scope.launch {
                actions.restore(backup, replace)
                tell(true, "Restored", if (replace) "The app now holds what the backup held." else "What was missing has been added.")
            }
        }
        AlertDialog(
            modifier = Modifier.feelsTaps(),
            onDismissRequest = { opened = null },
            title = { Text("Backup of ${momentLabel(backup.made)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val data = backup.data
                    val dates = data.txns.map { it.date }
                    Text(
                        listOfNotNull(
                            "${data.txns.size} entries" + if (dates.isEmpty()) "" else ", from ${dayLabel(dates.min())} to ${dayLabel(dates.max())}",
                            "${data.routines.size} routines".takeIf { data.routines.isNotEmpty() },
                            "${data.rounds.distinctBy { it.purchase }.size} Koko buys".takeIf { data.rounds.isNotEmpty() },
                            "${data.budgets.size} monthly limits".takeIf { data.budgets.isNotEmpty() },
                        ).joinToString("\n"),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text("Add keeps what you have and fills in what is missing. Replace first deletes everything in the app now.")
                }
            },
            confirmButton = { TextButton(onClick = { restore(false) }) { Text("Add") } },
            dismissButton = {
                TextButton(onClick = { opened = null }) { Text("Cancel") }
                TextButton(onClick = { restore(true) }) { Text("Replace", color = MaterialTheme.colorScheme.error) }
            },
        )
    }
    message?.let { (title, text) ->
        AlertDialog(
            modifier = Modifier.feelsTaps(),
            onDismissRequest = { message = null }, title = { Text(title) }, text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

private fun whenLabel(millis: Long) = momentLabel(LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()))
private fun momentLabel(at: LocalDateTime) = "${dayLabel(at.toLocalDate())}, ${timeLabel(at.toLocalTime())}"
