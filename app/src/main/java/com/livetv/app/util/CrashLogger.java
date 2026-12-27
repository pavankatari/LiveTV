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

public final class CrashLogger {
    private static final String FILE_NAME = "last_crash.txt";

    private CrashLogger() {}

    public static void install(final Context context) {
        try {
            final Context appContext = context.getApplicationContext();
            final Thread.UncaughtExceptionHandler previous =
                    Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
                try {
                    StringWriter sw = new StringWriter();
                    throwable.printStackTrace(new PrintWriter(sw));
                    String text = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                            .format(new Date()) + "\n" + sw.toString();
                    File file = new File(appContext.getFilesDir(), FILE_NAME);
                    FileWriter writer = new FileWriter(file);
                    writer.write(text);
                    writer.close();
                } catch (Exception ignored) {
                }
                if (previous != null) {
                    previous.uncaughtException(thread, throwable);
                } else {
                    throw new RuntimeException(throwable);
                }
            });
        } catch (Exception ignored) {
        }
    }

    public static String readLastCrash(Context context) {
        try {
            File file = new File(context.getFilesDir(), FILE_NAME);
            if (!file.exists()) {
                return null;
            }
            BufferedReader reader = new BufferedReader(new FileReader(file));
            StringBuilder sb = new StringBuilder();
            String line;
            int lines = 0;
            while ((line = reader.readLine()) != null && lines < 60) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append(line);
                lines++;
            }
            reader.close();
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static void clearLastCrash(Context context) {
        try {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            if (file.exists()) file.delete();
        } catch (Exception ignored) {
        }
    }
}
