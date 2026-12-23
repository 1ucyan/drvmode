package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

import javax.net.ssl.SSLException;

/**
 * Looks for a newer version on the owner's site and downloads it. Installing is left to the system's own
 * installer, which also refuses an APK signed with another key. The settings screen polls {@link #state()}.
 */
final class Updater {
    enum State { UNKNOWN, CHECKING, LATEST, AVAILABLE, DOWNLOADING, READY, FAILED }

    static final String SITE = "https://vnlab.ru/drvmode/";
    static final String LATEST = "latest.json";
    static final long CHECK_MS = 3 * 60 * 60 * 1000L;
    /** The first look after the service starts, when the head unit may be online already, and the later ones. */
    static final long FIRST_MS = 60 * 1000L;
    static final long RETRY_MS = 30 * 60 * 1000L;

    private static final int TIMEOUT_MS = 15000;
    private static final int MAX_LATEST = 64 * 1024;
    private static final int MAX_APK = 50 * 1024 * 1024;
    private static final String FOUND = "found";
    private static final String CHECKED = "checked";

    private static Updater instance;

    private final Context context;
    private final String site;
    /** Apart from the settings: a reset or a settings file must not touch it. */
    private final SharedPreferences store;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "updater");
        thread.setDaemon(true);
        return thread;
    });

    private State state = State.UNKNOWN;
    private Release release;
    private int percent;
    private int error;

    /** What latest.json tells about the newest version. */
    static final class Release {
        final int code;
        final String name;
        final String file;
        final int size;
        final String sha256;
        final String notes;

        Release(String json) throws JSONException {
            JSONObject root = new JSONObject(json);
            code = root.getInt("versionCode");
            name = root.getString("versionName");
            file = root.getString("file");
            size = root.getInt("size");
            sha256 = root.getString("sha256").toLowerCase(Locale.ROOT);
            JSONArray lines = root.getJSONArray("notes");
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < lines.length(); i++) {
                text.append(i == 0 ? "" : "\n").append("• ").append(lines.getString(i));
            }
            notes = text.toString();
            // Only a file next to latest.json, never another address.
            if (!file.matches("[A-Za-z0-9][A-Za-z0-9.-]*\\.apk") || size <= 0 || size > MAX_APK) {
                throw new JSONException("bad file");
            }
        }
    }

    /** The downloaded file is not the one latest.json describes. */
    private static final class WrongFile extends IOException {
        private static final long serialVersionUID = 1;

        WrongFile(String message) {
            super(message);
        }
    }

    private Runnable listener;

    Updater(Context context, String site) {
        this.context = context.getApplicationContext();
        this.site = site;
        store = context.getSharedPreferences("update", Context.MODE_PRIVATE);
        String found = store.getString(FOUND, null);
        if (found != null) {
            try {
                accept(new Release(found));
            } catch (JSONException e) {
                Log.w("ModeBar", "stored release not read", e);
            }
        }
    }

    static synchronized Updater of(Context context) {
        if (instance == null) {
            instance = new Updater(context, SITE);
        }
        return instance;
    }

    static synchronized void replace(Updater updater) {
        instance = updater;
    }

    /** Where the APK waits for the installer; ApkProvider hands it out. */
    static File apk(Context context) {
        return new File(new File(context.getCacheDir(), "update"), "DrvMode-F7.apk");
    }

    /** Told, on any thread, when it has become known which version is on the site. */
    synchronized void setListener(Runnable listener) {
        this.listener = listener;
    }

    synchronized State state() {
        // The system may empty the cache at any time.
        if (state == State.READY && !apk(context).exists()) {
            state = State.AVAILABLE;
        }
        return state;
    }

    synchronized Release release() {
        return release;
    }

    synchronized int percent() {
        return percent;
    }

    /** Text of the last failure. */
    synchronized int error() {
        return error;
    }

    synchronized boolean hasNewer() {
        return release != null;
    }

    /** The look every three hours: the service asks every half an hour whether it is due. */
    void schedule(Handler handler, SharedPreferences prefs) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (Prefs.flag(prefs, Prefs.UPDATE_CHECK) && isDue(System.currentTimeMillis())) {
                    check(true);
                }
                handler.postDelayed(this, RETRY_MS);
            }
        }, FIRST_MS);
    }

    /** The clock of the head unit may have been wrong last time, so a time in the future counts as none. */
    boolean isDue(long now) {
        long last = store.getLong(CHECKED, 0);
        return now < last || now - last >= CHECK_MS;
    }

    /** @param quiet a look nobody asked for: its failure is not shown. */
    synchronized void check(boolean quiet) {
        if (state == State.CHECKING || state == State.DOWNLOADING || (quiet && state() == State.READY)) {
            return;
        }
        State before = state;
        state = State.CHECKING;
        worker.execute(() -> {
            try {
                ByteArrayOutputStream text = new ByteArrayOutputStream();
                read(LATEST, MAX_LATEST, text, null);
                String json = new String(text.toByteArray(), StandardCharsets.UTF_8);
                Release found = new Release(json);
                store.edit().putString(FOUND, json).putLong(CHECKED, System.currentTimeMillis()).apply();
                accept(found);
                DiagLog.add("Обновление: на сайте версия " + found.name);
            } catch (IOException | JSONException e) {
                if (quiet) {
                    Log.i("ModeBar", "no update check: " + e);
                    set(before);
                } else {
                    fail(e);
                }
            }
        });
    }

    synchronized void download() {
        if (release == null || state == State.CHECKING || state == State.DOWNLOADING) {
            return;
        }
        Release wanted = release;
        percent = 0;
        state = State.DOWNLOADING;
        worker.execute(() -> {
            File file = apk(context);
            try {
                fetch(wanted, file);
                DiagLog.add("Обновление: скачана версия " + wanted.name);
                set(State.READY);
            } catch (IOException | GeneralSecurityException e) {
                file.delete();
                fail(e);
            }
        });
    }

    private void fetch(Release wanted, File file) throws IOException, GeneralSecurityException {
        file.getParentFile().mkdirs();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        int size;
        try (FileOutputStream out = new FileOutputStream(file)) {
            size = read(wanted.file, wanted.size, new OutputStream() {
                @Override
                public void write(int value) throws IOException {
                    write(new byte[] {(byte) value}, 0, 1);
                }

                @Override
                public void write(byte[] bytes, int from, int count) throws IOException {
                    digest.update(bytes, from, count);
                    out.write(bytes, from, count);
                }
            }, done -> {
                synchronized (this) {
                    percent = (int) (100L * done / wanted.size);
                }
            });
        }
        StringBuilder sum = new StringBuilder();
        for (byte b : digest.digest()) {
            sum.append(String.format(Locale.ROOT, "%02x", b));
        }
        if (size != wanted.size || !sum.toString().equals(wanted.sha256)) {
            throw new WrongFile("checksum");
        }
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(file.getPath(), 0);
        if (info == null || !context.getPackageName().equals(info.packageName)
                || info.getLongVersionCode() != wanted.code) {
            throw new WrongFile("package");
        }
    }

    /** Copies a file of the site to the stream; returns its length. */
    private int read(String name, int limit, OutputStream out, IntConsumer progress) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(site + name).openConnection();
        try {
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            // Without this the system names the model of the head unit.
            connection.setRequestProperty("User-Agent", "DrvModeF7");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new WrongFile("HTTP " + connection.getResponseCode());
            }
            int total = 0;
            byte[] buffer = new byte[16 * 1024];
            try (InputStream in = connection.getInputStream()) {
                for (int count = in.read(buffer); count >= 0; count = in.read(buffer)) {
                    total += count;
                    if (total > limit) {
                        throw new WrongFile("too long");
                    }
                    out.write(buffer, 0, count);
                    if (progress != null) {
                        progress.accept(total);
                    }
                }
            }
            return total;
        } finally {
            connection.disconnect();
        }
    }

    private synchronized void accept(Release found) {
        boolean newer = found.code > ownCode();
        boolean sameFile = newer && release != null && release.sha256.equals(found.sha256);
        if (!sameFile) {
            // Left from the update that has just been installed, or already replaced on the site.
            apk(context).delete();
        }
        release = newer ? found : null;
        state = !newer ? State.LATEST : sameFile && apk(context).exists() ? State.READY : State.AVAILABLE;
        if (listener != null) {
            listener.run();
        }
    }

    private long ownCode() {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private synchronized void set(State next) {
        state = next;
    }

    private synchronized void fail(Exception e) {
        DiagLog.add("Обновление не удалось: " + e);
        // The clock of a head unit without a signal is often wrong, and then no certificate is valid.
        error = e instanceof SSLException ? R.string.update_error_secure
                : e instanceof WrongFile || !(e instanceof IOException) ? R.string.update_error_file
                : R.string.update_error_link;
        state = State.FAILED;
    }
}
