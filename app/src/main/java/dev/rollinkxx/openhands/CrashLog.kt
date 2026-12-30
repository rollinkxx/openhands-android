package dev.rollinkxx.openhands

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File

/** Writes the stack trace of an uncaught crash to Downloads so the user can share it. */
object CrashLog {
    private const val FILE_NAME = "openhands-crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(app, Log.getStackTraceString(error))
            previous?.uncaughtException(thread, error)
        }
    }

    private fun write(context: Context, text: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                    return
                }
            }
        } catch (_: Throwable) {
            // Fall back to app storage below.
        }
        try {
            File(context.getExternalFilesDir(null), FILE_NAME).writeText(text)
        } catch (_: Throwable) {
            // Nothing else to try.
        }
    }
}
