package com.haval.modebar;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * The last events of the app, kept in its own folder so that they outlive a restart or a crash.
 * The diagnostics screen shows them and saves them to a file the owner can send.
 */
final class DiagLog {
    static final int LIMIT = 200;
    private static final String FILE = "log.txt";

    private static final Deque<String> lines = new ArrayDeque<>();
    private static File file;

    private DiagLog() {}

    /** Reads what earlier runs left; until then events are kept in memory only. */
    static synchronized void init(Context context) {
        File found = new File(context.getApplicationContext().getFilesDir(), FILE);
        if (found.equals(file)) {
            return;
        }
        file = found;
        Deque<String> earlier = new ArrayDeque<>();
        if (file.exists()) {
            try {
                earlier.addAll(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                Log.w("ModeBar", "log not read", e);
            }
        }
        earlier.addAll(lines);
        lines.clear();
        lines.addAll(earlier);
        trim();
    }

    static synchronized void add(String event) {
        String stamp = new SimpleDateFormat("dd.MM HH:mm:ss.SSS", Locale.ROOT).format(new Date());
        for (String line : event.split("\n")) {
            lines.addLast(stamp + "  " + line);
            stamp = "                  ";
        }
        trim();
        save();
    }

    static synchronized List<String> lines() {
        return new ArrayList<>(lines);
    }

    static synchronized void clear() {
        lines.clear();
        save();
    }

    /** Writes the stack of a crash down before the process goes. */
    static void catchCrashes() {
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous instanceof CrashLogger) {
            return;
        }
        Thread.setDefaultUncaughtExceptionHandler(new CrashLogger(previous));
    }

    private static void trim() {
        while (lines.size() > LIMIT) {
            lines.removeFirst();
        }
    }

    private static void save() {
        if (file == null) {
            return;
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w("ModeBar", "log not saved", e);
        }
    }

    private static final class CrashLogger implements Thread.UncaughtExceptionHandler {
        private final Thread.UncaughtExceptionHandler previous;

        CrashLogger(Thread.UncaughtExceptionHandler previous) {
            this.previous = previous;
        }

        @Override
        public void uncaughtException(Thread thread, Throwable error) {
            StringWriter stack = new StringWriter();
            error.printStackTrace(new PrintWriter(stack));
            String[] stackLines = stack.toString().split("\n");
            StringBuilder head = new StringBuilder("Сбой в потоке " + thread.getName() + ":");
            for (int i = 0; i < stackLines.length && i < 15; i++) {
                head.append('\n').append(stackLines[i].trim());
            }
            add(head.toString());
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        }
    }
}
