package com.moneybalancer.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val NAME = "Money Balancer backup "
private const val KEPT = 7

/** Writes backups to the folder the user picked, one file a day, and clears away old ones. */
class BackupFolder(private val context: Context) {
    private val files get() = context.contentResolver

    /** False when the folder is gone or can no longer be written to. */
    suspend fun write(folder: String, data: AllData): Boolean = withContext(Dispatchers.IO) {
        try {
            val now = LocalDateTime.now()
            val text = writeBackup(data, now)
            readBackup(text) // a backup that can't be read back is worse than an error now
            val tree = Uri.parse(folder)
            val name = "$NAME${now.toLocalDate()}.txt"
            val before = list(tree)
            // Written under its own name first, so a full disk can't ruin today's earlier backup.
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val new = DocumentsContract.createDocument(files, parent, "text/plain", name) ?: throw IOException("No file was made")
            put(new, text)
            val (today, older) = before.filter { it.first.startsWith(NAME) }.partition { it.first.startsWith(name.removeSuffix(".txt")) }
            (today + older.sortedByDescending { it.first }.drop(KEPT - 1)).forEach { DocumentsContract.deleteDocument(files, it.second) }
            // The phone called it "… (1)" while the earlier one was there. Some folders can't rename, which is fine.
            if (today.any { it.first == name }) runCatching { DocumentsContract.renameDocument(files, new, name) }
            true
        } catch (e: Exception) {
            Log.w("Backup", "The backup couldn't be written", e)
            false
        }
    }

    suspend fun writeInside(data: AllData) = withContext(Dispatchers.IO) {
        File(context.filesDir, "before-update.txt").writeText(writeBackup(data, LocalDateTime.now()))
    }

    fun put(target: Uri, text: String) {
        (files.openOutputStream(target, "wt") ?: throw IOException("The file can't be opened")).use { it.write(text.toByteArray()) }
    }

    private fun list(tree: Uri): List<Pair<String, Uri>> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return files.query(children, arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { rows ->
            buildList {
                while (rows.moveToNext()) add(rows.getString(0).orEmpty() to DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(1)))
            }
        }.orEmpty()
    }
}
