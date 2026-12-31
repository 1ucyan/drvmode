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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;

/**
 * Looks for a newer version on the owner's site, the main place, and in the owner's open folder on Yandex Disk, the
 * reserve, and downloads it. Installing is left to the system's own installer, which also refuses an APK signed with
 * another key. The settings screen polls {@link #state()}.
 *
 * A look by itself asks both places: test versions are only on the disk, and some networks do not let the site through.
 * A look by a button asks the one the button names.
 *
 * Yandex closes a file for a day when it is downloaded too often, so on the disk the number of the newest version
 * stands in the name, latest-34.json: a look reads only the list of names.
 */
final class Updater {
    enum State { UNKNOWN, CHECKING, LATEST, AVAILABLE, DOWNLOADING, READY, FAILED }

    enum Source {
        /** The site. */
        MAIN,
        /** Yandex Disk. */
        RESERVE
    }

    static final String SITE = "https://vnlab.ru/drvmode/";
    static final String LATEST = "latest.json";
    /** Asked without a login. The folder is open to everyone who has the link. */
    static final String DISK = "https://cloud-api.yandex.net/v1/disk/public/resources";
    static final String FOLDER = "https://disk.yandex.ru/d/kI2TzfKLlZaC9w";
    static final long CHECK_MS = 3 * 60 * 60 * 1000L;
    /** The first look after the service starts, when the head unit may be online already, and the later ones. */
    static final long FIRST_MS = 60 * 1000L;
    static final long RETRY_MS = 30 * 60 * 1000L;

    private static final int TIMEOUT_MS = 15000;
    private static final int MAX_LATEST = 64 * 1024;
    private static final int MAX_LIST = 256 * 1024;
    private static final int MAX_REDIRECTS = 5;
    /** "test" is a test version: only a test version takes it, see isTest. */
    private static final Pattern NUMBERED = Pattern.compile("(latest|test)-([0-9]{1,6})\\.json");
    private static final int MAX_APK = 50 * 1024 * 1024;
    private static final String FOUND = "found";
    private static final String FOUND_AT = "found_at";
    private static final String CHECKED = "checked";

    private static Updater instance;

    private final Context context;
    private final String site;
    /** Null when only the site is asked. */
    private final String disk;
    /** Apart from the settings: a reset or a settings file must not touch it. */
    private final SharedPreferences store;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "updater");
        thread.setDaemon(true);
        return thread;
    });

    private State state = State.UNKNOWN;
    private Release release;
    /** Where the release was found. */
    private Source source = Source.MAIN;
    /** What the last look has heard from; null for both. */
    private Source heard;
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

    private static final class Answer {
        final Source source;
        final String json;
        /** Null when the place has nothing newer than this version. */
        final Release release;

        Answer(Source source, String json, Release release) {
            this.source = source;
            this.json = json;
            this.release = release;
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
        this(context, site, null);
    }

    Updater(Context context, String site, String disk) {
        this.context = context.getApplicationContext();
        this.site = site;
        this.disk = disk;
        store = context.getSharedPreferences("update", Context.MODE_PRIVATE);
        String found = store.getString(FOUND, null);
        if (found != null) {
            try {
                Release known = new Release(found);
                if (known.code > ownCode()) {
                    accept(known, Source.RESERVE.name().equals(store.getString(FOUND_AT, null)) ? Source.RESERVE
                            : Source.MAIN);
                } else {
                    // Left from the update that has just been installed.
                    apk(context).delete();
                }
            } catch (JSONException e) {
                Log.w("ModeBar", "stored release not read", e);
            }
        }
    }

    static synchronized Updater of(Context context) {
        if (instance == null) {
            instance = new Updater(context, SITE, DISK);
        }
        return instance;
    }

    static synchronized void replace(Updater updater) {
        instance = updater;
    }

    /** Where the APK waits for the installer; ApkProvider hands it out. */
    static File apk(Context context) {
        return new File(new File(context.getCacheDir(), "update"), "OneTap.apk");
    }

    /** Told, on any thread, when it has become known which version is the newest. */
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

    /** What the last look has heard from; null when that was both places. */
    synchronized Source heard() {
        return heard;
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
                    look();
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

    /** A look nobody asked for, in both places: its failure is not shown. */
    synchronized void look() {
        if (state() != State.READY) {
            ask(true, disk == null ? new Source[] {Source.MAIN} : Source.values());
        }
    }

    synchronized void check(Source source) {
        ask(false, source);
    }

    private synchronized void ask(boolean quiet, Source... sources) {
        if (state == State.CHECKING || state == State.DOWNLOADING) {
            return;
        }
        State before = state;
        state = State.CHECKING;
        worker.execute(() -> {
            List<Answer> answers = new ArrayList<>();
            Exception failure = null;
            for (Source place : sources) {
                try {
                    String json = place == Source.MAIN ? text(new URL(site + LATEST), false, MAX_LATEST) : newestOnDisk();
                    Release found = json == null ? null : new Release(json);
                    answers.add(new Answer(place, json, found != null && found.code > ownCode() ? found : null));
                } catch (IOException | JSONException e) {
                    Log.i("ModeBar", "no answer, " + place + ": " + e);
                    failure = e;
                }
            }
            if (!answers.isEmpty()) {
                take(answers);
            } else if (quiet) {
                set(before);
            } else {
                fail(failure, sources[0] == Source.MAIN ? R.string.update_error_main : R.string.update_error_reserve);
            }
        });
    }

    /** The newest of what the places have and of what is known from a place that has not answered now. */
    private synchronized void take(List<Answer> answers) {
        Answer best = null;
        boolean asked = false;
        for (Answer answer : answers) {
            asked |= answer.source == source;
            if (answer.release != null && (best == null || answer.release.code > best.release.code)) {
                best = answer;
            }
        }
        heard = answers.size() == 1 ? answers.get(0).source : null;
        SharedPreferences.Editor editor = store.edit().putLong(CHECKED, System.currentTimeMillis());
        if (release != null && !asked && (best == null || release.code > best.release.code)) {
            accept(release, source);
        } else {
            editor.putString(FOUND, best == null ? null : best.json)
                    .putString(FOUND_AT, best == null ? null : best.source.name());
            accept(best == null ? null : best.release, best == null ? Source.MAIN : best.source);
        }
        editor.apply();
        DiagLog.add(release == null ? "Обновление: новой версии нет"
                : "Обновление: выложена версия " + release.name + " (" + name(source) + ")");
    }

    private static String name(Source source) {
        return source == Source.MAIN ? "основной сервер" : "запасной сервер";
    }

    synchronized void download() {
        if (release == null || state == State.CHECKING || state == State.DOWNLOADING) {
            return;
        }
        Release wanted = release;
        Source from = source;
        percent = 0;
        state = State.DOWNLOADING;
        worker.execute(() -> {
            File file = apk(context);
            try {
                fetch(wanted, from, file);
                DiagLog.add("Обновление: скачана версия " + wanted.name);
                set(State.READY);
            } catch (IOException | JSONException | GeneralSecurityException e) {
                file.delete();
                fail(e, R.string.update_error_link);
            }
        });
    }

    /** Text about the newest version; null when the disk has none newer than this one. */
    private String newestOnDisk() throws IOException, JSONException {
        JSONArray items = new JSONObject(text(new URL(disk + "?limit=1000&fields=_embedded.items.name&public_key="
                + encode(FOLDER)), false, MAX_LIST)).getJSONObject("_embedded").getJSONArray("items");
        int code = 0;
        String newest = null;
        for (int i = 0; i < items.length(); i++) {
            Matcher name = NUMBERED.matcher(items.getJSONObject(i).getString("name"));
            if (name.matches() && (isTest() || "latest".equals(name.group(1))) && Integer.parseInt(name.group(2)) > code) {
                code = Integer.parseInt(name.group(2));
                newest = name.group();
            }
        }
        if (newest == null || code <= ownCode()) {
            return null;
        }
        String known = store.getString(FOUND, null);
        if (known != null && Source.RESERVE.name().equals(store.getString(FOUND_AT, null)) && new Release(known).code == code) {
            return known;
        }
        String json = text(onDisk(newest), true, MAX_LATEST);
        if (new Release(json).code != code) {
            throw new WrongFile("another version inside");
        }
        return json;
    }

    /** The address from which the disk hands out a file at the moment. */
    private URL onDisk(String name) throws IOException, JSONException {
        return new URL(new JSONObject(text(new URL(disk + "/download?public_key=" + encode(FOLDER) + "&path="
                + encode("/" + name)), false, MAX_LATEST)).getString("href"));
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value, "UTF-8");
    }

    /** From where the version was found, or else from the other place: the checksum tells whether it is the same file. */
    private void fetch(Release wanted, Source from, File file)
            throws IOException, JSONException, GeneralSecurityException {
        try {
            fetchAt(wanted, from, file);
        } catch (IOException | JSONException e) {
            if (disk == null) {
                throw e;
            }
            Source other = from == Source.MAIN ? Source.RESERVE : Source.MAIN;
            DiagLog.add("Обновление: не скачалось, беру в другом месте (" + name(other) + "): " + e);
            try {
                fetchAt(wanted, other, file);
            } catch (IOException | JSONException second) {
                e.addSuppressed(second);
                throw e;
            }
        }
    }

    private void fetchAt(Release wanted, Source from, File file)
            throws IOException, JSONException, GeneralSecurityException {
        if (from == Source.RESERVE) {
            fetch(onDisk(wanted.file), true, wanted, file);
        } else {
            fetch(new URL(site + wanted.file), false, wanted, file);
        }
    }

    private void fetch(URL from, boolean onDisk, Release wanted, File file)
            throws IOException, GeneralSecurityException {
        file.getParentFile().mkdirs();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        int size;
        try (FileOutputStream out = new FileOutputStream(file)) {
            size = read(from, onDisk, wanted.size, new OutputStream() {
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

    private String text(URL from, boolean onDisk, int limit) throws IOException {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        read(from, onDisk, limit, text, null);
        return new String(text.toByteArray(), StandardCharsets.UTF_8);
    }

    /** The disk sends from server to server, but never away from Yandex. */
    private boolean isDisk(URL url) throws IOException {
        URL api = new URL(disk);
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return url.getProtocol().equals(api.getProtocol())
                && (host.equals(api.getHost()) || host.endsWith(".yandex.ru") || host.endsWith(".yandex.net"));
    }

    /** Copies a file to the stream; returns its length. Only the disk may send to another address. */
    private int read(URL from, boolean onDisk, int limit, OutputStream out, IntConsumer progress)
            throws IOException {
        URL url = from;
        for (int i = 0; i <= MAX_REDIRECTS; i++) {
            if (onDisk && !isDisk(url)) {
                throw new WrongFile("address " + url.getHost());
            }
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setConnectTimeout(TIMEOUT_MS);
                connection.setReadTimeout(TIMEOUT_MS);
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                // Without this the system names the model of the head unit.
                connection.setRequestProperty("User-Agent", "OneTap");
                int code = connection.getResponseCode();
                String next = connection.getHeaderField("Location");
                if (onDisk && code / 100 == 3 && next != null) {
                    url = new URL(url, next);
                    continue;
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    // Also a network that answers in the place of the server.
                    throw new IOException("HTTP " + code);
                }
                return copy(connection, limit, out, progress);
            } finally {
                connection.disconnect();
            }
        }
        throw new WrongFile("too many redirects");
    }

    private static int copy(HttpURLConnection connection, int limit, OutputStream out, IntConsumer progress)
            throws IOException {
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
    }

    /** @param found null when there is nothing newer. */
    private synchronized void accept(Release found, Source place) {
        boolean sameFile = found != null && release != null && release.sha256.equals(found.sha256);
        if (!sameFile) {
            // Of another version, or already replaced by the owner.
            apk(context).delete();
        }
        release = found;
        source = place;
        state = found == null ? State.LATEST : sameFile && apk(context).exists() ? State.READY : State.AVAILABLE;
        if (listener != null) {
            listener.run();
        }
    }

    private boolean isTest() {
        return BuildInfo.version(context).endsWith("-test");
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

    /** @param noLink what to say when it is about the connection */
    private synchronized void fail(Exception e, int noLink) {
        DiagLog.add("Обновление не удалось: " + e);
        // The clock of a head unit without a signal is often wrong, and then no certificate is valid.
        error = e instanceof SSLException ? R.string.update_error_secure
                : e instanceof WrongFile || !(e instanceof IOException) ? R.string.update_error_file
                : noLink;
        state = State.FAILED;
    }
}
