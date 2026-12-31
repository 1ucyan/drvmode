package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The FM radio of the car without its own screen. What it is at is read from the adapter; the commands go to the
 * factory radio service (RadioLink), which takes the sound over from the phone and hands it back, as it does for the
 * factory screen. If the service does nothing while the radio is playing, the same command goes to the adapter in the
 * way the service itself sends it (seen in the car's log of 25.12.2026).
 */
final class Radio {
    /** Stones for the user's stations. */
    static final int PLACES = 6;

    /** What is tuned in, a JSON object; writing it tunes. While the radio seeks it runs through every step. */
    static final String STATION = "sys.radio.rds_cur_channel_info";
    static final String PLAYING = "sys.radio.play_state";
    static final String SEEKING = "sys.radio.search_state";
    /** JSON arrays: what the car has found and what is saved on its own screen. */
    static final String FOUND = "sys.radio.rds_fm_valid_station_list";
    static final String FACTORY = "sys.radio.rds_fm_favorite_station_list";
    static final String CONTROL = "sys.radio.play_control_action";
    static final String[] KEYS = {STATION, PLAYING, SEEKING, FOUND, FACTORY};

    private static final String CONTROL_PAUSE = "0";
    private static final String CONTROL_PLAY = "1";
    private static final String CONTROL_SEEK_UP = "7";
    private static final String CONTROL_SEEK_DOWN = "8";

    /** The factory service's own names of its commands. */
    static final String PLAY = "CONTROLLER_COMMAND_MEDIA_PLAY";
    static final String PAUSE = "CONTROLLER_COMMAND_MEDIA_PAUSE";
    static final String SEEK_UP = "CONTROLLER_COMMAND_MEDIA_SKIP_TO_NEXT";
    static final String SEEK_DOWN = "CONTROLLER_COMMAND_MEDIA_SKIP_TO_PREVIOUS";
    static final String TUNE = "CONTROLLER_COMMAND_MEDIA_PLAY_FROM_ID";

    /** The service may have to be started first. */
    static final long SERVICE_MS = 4000;
    static final long DIRECT_MS = 3000;
    /** The service waits this long too between the station and the sound. */
    private static final long TUNED_MS = 500;

    static final int LOWEST = 87500;
    static final int HIGHEST = 108000;

    interface Link {
        void send(String command, Bundle extras);

        void close();
    }

    static final class Station {
        /** kHz. */
        final int freq;
        /** "" when nobody has told it. */
        final String name;

        Station(int freq, String name) {
            this.freq = freq;
            this.name = name == null ? "" : name.trim();
        }
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final CarControls.Car car;
    private final Link link;
    private final Handler handler;
    private final Runnable onChange;

    private int freq;
    /** As the station sends it: in parts, and only some seconds after tuning. */
    private String sentName = "";
    private boolean playing;
    private boolean seeking;
    private List<Station> found = new ArrayList<>();
    private List<Station> factory = new ArrayList<>();

    /** Shown at once after a tap, until the car says the same or the time is over. */
    private int askedFreq;
    private Boolean askedPlaying;
    private BooleanSupplier done;
    private Runnable timeout;
    /** Which way the search asked for here goes, 0 for one of the car's own. */
    private int seekingTo;
    /** The radio has moved since a seek was asked for. */
    private boolean moved;
    private Toast toast;

    Radio(Context context, SharedPreferences prefs, CarControls.Car car, Link link, Handler handler,
            Runnable onChange) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        this.link = link;
        this.handler = handler;
        this.onChange = onChange;
    }

    void close() {
        stopWaiting();
        link.close();
    }

    // ----- what the car tells -----

    void onValue(String key, String value) {
        switch (key) {
            case STATION:
                onStation(value);
                break;
            case PLAYING:
                playing = isOne(value);
                break;
            case SEEKING:
                seeking = isOne(value);
                moved |= seeking;
                if (!seeking) {
                    seekingTo = 0;
                }
                break;
            case FOUND:
                found = parse(value);
                break;
            default:
                factory = parse(value);
                break;
        }
        settle();
        onChange.run();
    }

    void onLinkLost() {
        stopWaiting();
        freq = 0;
        sentName = "";
        playing = false;
        seeking = false;
        onChange.run();
    }

    private void onStation(String value) {
        int before = freq;
        freq = 0;
        sentName = "";
        try {
            JSONObject station = new JSONObject(value == null ? "" : value);
            // The other bands are not for these stones.
            if (station.optInt("band") == 0) {
                freq = station.optInt("freq");
                sentName = station.optString("ps").trim();
            }
        } catch (JSONException e) {
            // Nothing is tuned in.
        }
        moved |= freq != before;
    }

    /** "[1]"; a plain "1" is taken as well. */
    private static boolean isOne(String value) {
        return value != null && value.replaceAll("[\\[\\] ]", "").equals("1");
    }

    private static List<Station> parse(String value) {
        List<Station> stations = new ArrayList<>();
        try {
            JSONArray all = new JSONArray(value == null ? "" : value);
            for (int i = 0; i < all.length(); i++) {
                JSONObject one = all.optJSONObject(i);
                if (one != null && one.optInt("band") == 0 && one.optInt("freq") > 0) {
                    stations.add(new Station(one.optInt("freq"), one.optString("ps")));
                }
            }
        } catch (JSONException e) {
            // An empty list is told as nothing at all.
        }
        return stations;
    }

    // ----- what is shown -----

    /** 0 when nothing is tuned in or the car has not told. */
    int freq() {
        return askedFreq != 0 ? askedFreq : freq;
    }

    boolean isPlaying() {
        return askedPlaying != null ? askedPlaying : playing;
    }

    boolean isSeeking() {
        return seeking && askedFreq == 0;
    }

    /** Whether it searches this way; of a search begun elsewhere the way is not known. */
    boolean isSeeking(int direction) {
        return isSeeking() && (seekingTo == 0 || seekingTo == direction);
    }

    /** The user's own name for it first, "" if there is none at all. */
    String name() {
        return nameOf(freq());
    }

    String nameOf(int wanted) {
        for (Station station : places()) {
            if (station != null && station.freq == wanted && !station.name.isEmpty()) {
                return station.name;
            }
        }
        return toldName(wanted);
    }

    private String toldName(int wanted) {
        if (wanted == freq && !sentName.isEmpty()) {
            return sentName;
        }
        for (List<Station> list : java.util.Arrays.asList(found, factory)) {
            for (Station station : list) {
                if (station.freq == wanted && !station.name.isEmpty()) {
                    return station.name;
                }
            }
        }
        return "";
    }

    List<Station> found() {
        return found;
    }

    /** "105,4", as the factory screen has it, or a dash. */
    static String text(int freq) {
        return freq <= 0 ? "–" : freq / 1000 + "," + freq % 1000 / 100;
    }

    /** "105,4 Europa". */
    String title(int freq) {
        return (text(freq) + " " + nameOf(freq)).trim();
    }

    String describe() {
        return text(freq) + (sentName.isEmpty() ? "" : " " + sentName) + (playing ? ", играет" : ", не играет")
                + (seeking ? ", ищет" : "") + "; найдено машиной: " + found.size();
    }

    // ----- the user's stations -----

    Station[] places() {
        return places(prefs, factory);
    }

    /**
     * By the stones, null for a free one. Until the user has changed anything these are the stations saved on the
     * car's own screen.
     */
    static Station[] places(SharedPreferences prefs, List<Station> factory) {
        Station[] places = new Station[PLACES];
        String saved = prefs.getString(Prefs.RADIO_STATIONS, null);
        if (saved == null) {
            for (int i = 0; i < PLACES && i < factory.size(); i++) {
                places[i] = factory.get(i);
            }
            return places;
        }
        try {
            JSONArray all = new JSONArray(saved);
            for (int i = 0; i < PLACES && i < all.length(); i++) {
                JSONObject one = all.optJSONObject(i);
                places[i] = one == null ? null : new Station(one.optInt("freq"), one.optString("name"));
            }
        } catch (JSONException e) {
            DiagLog.add("Станции радио не прочитаны: " + e);
        }
        return places;
    }

    /** A station that has another stone already changes places with what was here; null leaves the stone free. */
    static void put(SharedPreferences prefs, Station[] places, int place, Station station) {
        for (int i = 0; i < PLACES; i++) {
            if (station != null && places[i] != null && places[i].freq == station.freq) {
                places[i] = places[place];
            }
        }
        places[place] = station;
        JSONArray all = new JSONArray();
        for (Station one : places) {
            try {
                all.put(one == null ? JSONObject.NULL
                        : new JSONObject().put("freq", one.freq).put("name", one.name));
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        prefs.edit().putString(Prefs.RADIO_STATIONS, all.toString()).apply();
    }

    private static int placeOf(Station[] places, int freq) {
        for (int i = 0; i < PLACES; i++) {
            if (places[i] != null && places[i].freq == freq) {
                return i;
            }
        }
        return -1;
    }

    boolean isSaved() {
        return placeOf(places(), freq()) >= 0;
    }

    /** What is tuned in goes to the first free stone. */
    void save() {
        Station[] places = places();
        if (cannotSave()) {
            return;
        }
        if (placeOf(places, freq()) >= 0) {
            toast(context.getString(R.string.radio_saved_already, title(freq())));
            return;
        }
        for (int i = 0; i < PLACES; i++) {
            if (places[i] == null) {
                saveAt(i);
                return;
            }
        }
        toast(context.getString(R.string.radio_full));
    }

    /** As on any car radio: what is tuned in takes the stone. Is it the one already there, the stone becomes free. */
    void saveAt(int place) {
        if (cannotSave()) {
            return;
        }
        Station[] places = places();
        boolean same = places[place] != null && places[place].freq == freq();
        String title = title(freq());
        put(prefs, places, place, same ? null : new Station(freq(), name()));
        toast(context.getString(same ? R.string.radio_removed : R.string.radio_saved, title));
        onChange.run();
    }

    private boolean cannotSave() {
        if (freq() > 0 && !isSeeking()) {
            return false;
        }
        toast(context.getString(isSeeking() ? R.string.radio_wait : R.string.radio_nothing));
        return true;
    }

    // ----- commands -----

    void tune(int wanted) {
        stopWaiting();
        askedFreq = wanted;
        askedPlaying = true;
        Bundle extras = new Bundle();
        extras.putInt("bandType", 0);
        extras.putInt("freq", wanted);
        extras.putString("name", nameOf(wanted));
        ask(text(wanted), TUNE, extras, () -> playing && !seeking && freq == wanted, () -> {
            car.set(STATION, "{\"band\":0,\"freq\":" + wanted + "}", result -> {});
            handler.postDelayed(() -> car.set(CONTROL, CONTROL_PLAY, result -> {}), TUNED_MS);
        });
    }

    /** Pause or sound. */
    void toggle() {
        boolean wanted = !isPlaying();
        stopWaiting();
        askedPlaying = wanted;
        ask(wanted ? "включить" : "пауза", wanted ? PLAY : PAUSE, new Bundle(), () -> playing == wanted,
                () -> car.set(CONTROL, wanted ? CONTROL_PLAY : CONTROL_PAUSE, result -> {}));
    }

    /** To the next station the radio can hear; during a search it stops it. */
    void seek(int direction) {
        boolean stop = seeking;
        stopWaiting();
        moved = false;
        seekingTo = stop ? 0 : direction;
        ask(stop ? "остановить поиск" : direction < 0 ? "поиск вниз" : "поиск вверх",
                direction < 0 ? SEEK_DOWN : SEEK_UP, new Bundle(), () -> stop ? !seeking : moved,
                stop ? () -> {} : () -> car.set(CONTROL, direction < 0 ? CONTROL_SEEK_DOWN : CONTROL_SEEK_UP,
                        result -> {}));
    }

    /** To the next of the user's stations; without any it searches. */
    void step(int direction) {
        Station[] places = places();
        int from = placeOf(places, freq());
        int place = from >= 0 ? from : direction > 0 ? -1 : PLACES;
        for (int i = 0; i < PLACES; i++) {
            place = Math.floorMod(place + direction, PLACES);
            if (places[place] != null && place != from) {
                tune(places[place].freq);
                return;
            }
        }
        seek(direction);
    }

    private void ask(String what, String command, Bundle extras, BooleanSupplier done, Runnable direct) {
        DiagLog.add("Радио, команда: " + what + " (сейчас " + describe() + ")");
        this.done = done;
        timeout = () -> {
            // From silence only the service can start it: it has to take the sound over first.
            if (playing) {
                DiagLog.add("Радио: служба не сделала, команда напрямую (сейчас " + describe() + ")");
                timeout = this::giveUp;
                handler.postDelayed(timeout, DIRECT_MS);
                direct.run();
            } else {
                giveUp();
            }
        };
        handler.postDelayed(timeout, SERVICE_MS);
        link.send(command, extras);
        // What the car told before may be the same already; the command is sent all the same.
        settle();
        onChange.run();
    }

    private void settle() {
        if (done != null && done.getAsBoolean()) {
            DiagLog.add("Радио: сделано (" + describe() + ")");
            stopWaiting();
        }
    }

    private void giveUp() {
        DiagLog.add("Радио не ответило (" + describe() + ")");
        stopWaiting();
        seekingTo = 0;
        toast(context.getString(R.string.radio_no_answer));
        onChange.run();
    }

    private void stopWaiting() {
        if (timeout != null) {
            handler.removeCallbacks(timeout);
        }
        timeout = null;
        done = null;
        askedFreq = 0;
        askedPlaying = null;
    }

    private void toast(String text) {
        if (toast != null) {
            toast.cancel();
        }
        toast = Toast.makeText(context, text, Toast.LENGTH_LONG);
        toast.show();
    }
}
