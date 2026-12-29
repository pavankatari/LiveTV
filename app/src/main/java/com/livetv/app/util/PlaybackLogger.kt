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

object PlaybackLogger {
    private const val FILE_NAME = "last_playback_error.txt"

    fun write(context: Context, message: String) {
        try {
            val sw = StringWriter()
            sw.append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())).append('\n')
            sw.append(message ?: "Playback failed without details.")
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            FileWriter(file, false).use { writer -> writer.write(sw.toString()) }
        } catch (ignored: Exception) {}
    }

    fun append(context: Context, message: String) {
        try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            FileWriter(file, true).use { writer ->
                writer.write("\n\n")
                writer.write(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()))
                writer.write("\n")
                writer.write(message ?: "No details.")
            }
        } catch (ignored: Exception) {}
    }

    fun clear(context: Context) {
        try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
        } catch (ignored: Exception) {}
    }

    fun readLast(context: Context): String? {
        return try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (!file.exists()) return null
            BufferedReader(FileReader(file)).use { reader ->
                val text = StringBuilder()
                var lines = 0
                var line: String? = reader.readLine()
                while (line != null && lines < 100) {
                    if (text.length > 0) text.append('\n')
                    text.append(line)
                    lines++
                    line = reader.readLine()
                }
                text.toString()
            }
        } catch (_: Exception) {
            null
        }
    }
}
