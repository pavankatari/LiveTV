package com.livetv.app.util;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class PlaybackLogger {
    private static final String FILE_NAME = "last_playback_error.txt";

    private PlaybackLogger() {}

    public static void write(Context context, String message) {
        try {
            StringWriter sw = new StringWriter();
            sw.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(new Date())).append('\n');
            sw.append(message == null ? "Playback failed without details." : message);
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            try (FileWriter writer = new FileWriter(file, false)) {
                writer.write(sw.toString());
            }
        } catch (Exception ignored) {
        }
    }

    public static void append(Context context, String message) {
        try {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write("\n\n");
                writer.write(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()));
                writer.write("\n");
                writer.write(message == null ? "No details." : message);
            }
        } catch (Exception ignored) {
        }
    }

    public static void clear(Context context) {
        try {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            if (file.exists()) {
                file.delete();
            }
        } catch (Exception ignored) {
        }
    }

    public static String readLast(Context context) {
        try {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            if (!file.exists()) {
                return null;
            }
            StringBuilder text = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                int lines = 0;
                while ((line = reader.readLine()) != null && lines < 100) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(line);
                    lines++;
                }
            }
            return text.toString();
        } catch (Exception ignored) {
            return null;
        }
    }
}
