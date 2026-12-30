package fi.jspit.networkacceptance.device

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** Gives a report to where the user chooses: a file of their own or another application. */
class ReportFiles(private val context: Context) {
    private val folder = File(context.cacheDir, "reports")

    fun clear() {
        folder.deleteRecursively()
    }

    /** An intent for the share sheet. The copy in the cache replaces the one before it. */
    fun share(name: String, type: String, content: ByteArray): Intent {
        clear()
        if (!folder.mkdirs() && !folder.isDirectory) throw IOException("no folder for the report")
        val file = File(folder, name).apply { writeBytes(content) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", file)
        return Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun save(target: Uri, content: ByteArray) {
        val stream = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("the file cannot be written")
        stream.use { it.write(content) }
    }
}
