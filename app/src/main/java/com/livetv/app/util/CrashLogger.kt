package com.livetv.app.util

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLogger {
    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        try {
            val appContext = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    val sw = StringWriter()
                    throwable.printStackTrace(PrintWriter(sw))
                    val text =
                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) + "\n" + sw.toString()
                    val file = File(appContext.filesDir, FILE_NAME)
                    FileWriter(file).use { writer -> writer.write(text) }
                } catch (ignored: Exception) {}
                if (previous != null) {
                    previous.uncaughtException(thread, throwable)
                } else {
                    throw RuntimeException(throwable)
                }
            }
        } catch (ignored: Exception) {}
    }

    fun readLastCrash(context: Context): String? {
        return try {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return null
            BufferedReader(FileReader(file)).use { reader ->
                val sb = StringBuilder()
                var lines = 0
                var line: String? = reader.readLine()
                while (line != null && lines < 60) {
                    if (sb.length > 0) sb.append("\n")
                    sb.append(line)
                    lines++
                    line = reader.readLine()
                }
                sb.toString()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun clearLastCrash(context: Context) {
        try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
        } catch (ignored: Exception) {}
    }
}
