package com.haval.modebar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The car functions that can be put on the status bar, each on its own, in the order of the buttons, and those that
 * are only in the settings or on the floating menu.
 *
 * Keys and values are those the head unit's own screens were seen to send (klimat.md and svet.md), except the
 * steering effort and the emergency braking: these are from the code of the car's settings app, which lists 2, 0, 1 as
 * light, comfort, sport.
 */
enum CarButton {
    /** 2 is light, 0 comfort, 1 sport: the order of the car's own screen. */
    STEER(BarPrefs.STEER, R.string.steer_title, "car.drive_setting.steering_wheel_assist_mode",
            new String[] {"2", "0", "1"}, new int[] {R.string.steer_light, R.string.steer_comfort, R.string.steer_sport},
            R.drawable.ic_car_steer),

    AUTO(BarPrefs.CLIMATE, Kind.CHOICE, R.string.climate_auto, "car.hvac.auto_enable", "1", R.drawable.ic_car_auto),
    /** The climate screen writes both temperatures and the fan to keys of their own and the car answers in these. */
    TEMP_DRIVER(BarPrefs.CLIMATE, R.string.climate_temp_driver, "car.hvac.driver_temperature",
            "car.hvac.driver_temperature_stepless", 16, 32, 0.5f,
            R.drawable.ic_car_mark_driver),
    TEMP_PASSENGER(BarPrefs.CLIMATE, R.string.climate_temp_passenger, "car.hvac.pass_temperature",
            "car.hvac.passenger_temperature_stepless", 16, 32, 0.5f,
            R.drawable.ic_car_mark_passenger),
    FRONT_BLOW(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_front_blow, "car.hvac.front_defrost_enable", "1",
            R.drawable.ic_car_front_blow),
    FRONT_HEAT(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_front_heat, "car.hvac.front_windshield_heat", "1",
            R.drawable.ic_car_front_heat),
    REAR_HEAT(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_rear_heat, "car.hvac.rear_defrost_enable", "1",
            R.drawable.ic_car_rear_heat),
    FAN(BarPrefs.CLIMATE, R.string.climate_fan, "car.hvac.fan_speed", "car.hvac.fan_speed_stepless", 1, 7, 1,
            R.drawable.ic_car_fan),
    AC(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_ac, "car.hvac.ac_enable", "1", R.drawable.ic_car_ac),
    /** 0 is the air of the cabin, 1 that from outside. */
    RECIRCULATION(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_recirculation, "car.hvac.cycle_mode", "0",
            R.drawable.ic_car_recirculation),
    SYNC(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_sync, "car.hvac.sync_enable", "1", R.drawable.ic_car_sync),
    CLIMATE_POWER(BarPrefs.CLIMATE, Kind.SWITCH, R.string.climate_power, "car.hvac.power_mode", "1",
            R.drawable.ic_car_power),

    HEAT_DRIVER(BarPrefs.HEAT, Kind.LEVEL, R.string.heat_driver, "car.comfort_setting.driver_seat_heating_level_nine",
            "3", R.drawable.ic_car_seat_heat_driver),
    VENT_DRIVER(BarPrefs.HEAT, Kind.LEVEL, R.string.vent_driver,
            "car.comfort_setting.driver_seat_ventilation_level_nine", "3", R.drawable.ic_car_seat_vent_driver),
    HEAT_PASSENGER(BarPrefs.HEAT, Kind.LEVEL, R.string.heat_passenger,
            "car.comfort_setting.passenger_seat_heating_level_nine", "3", R.drawable.ic_car_seat_heat_passenger),
    VENT_PASSENGER(BarPrefs.HEAT, Kind.LEVEL, R.string.vent_passenger,
            "car.comfort_setting.passenger_seat_ventilation_level_nine", "3", R.drawable.ic_car_seat_vent_passenger),
    HEAT_WHEEL(BarPrefs.HEAT, Kind.SWITCH, R.string.heat_wheel, "car.basic.steer_wheel_heating_enable", "1",
            R.drawable.ic_car_wheel_heat),

    LIGHT_OFF(BarPrefs.LIGHT, Kind.CHOICE, R.string.light_off, "car.light_setting.headlight_switch", "0",
            R.drawable.ic_car_light_off),
    LIGHT_POSITION(BarPrefs.LIGHT, Kind.CHOICE, R.string.light_position, LIGHT_OFF.key, "1",
            R.drawable.ic_car_light_position),
    LIGHT_LOW(BarPrefs.LIGHT, Kind.CHOICE, R.string.light_low, LIGHT_OFF.key, "2", R.drawable.ic_car_light_low),
    LIGHT_AUTO(BarPrefs.LIGHT, Kind.CHOICE, R.string.light_auto, LIGHT_OFF.key, "3", R.drawable.ic_car_light_auto),
    LIGHT_FOG(BarPrefs.LIGHT, Kind.SWITCH, R.string.light_fog, "car.light_setting.rear_fog_lamp_enable", "1",
            R.drawable.ic_car_light_fog),
    LIGHT_AMBIENT(BarPrefs.LIGHT, Kind.SWITCH, R.string.light_ambient, "car.light_setting.ambient_light.enable", "1",
            R.drawable.ic_car_light_ambient),

    /** Only in the settings, see WiperChoice: the pause between the washer and the wipers, from the firmware's code. */
    WIPER_FAST(null, Kind.CHOICE, R.string.wiper_set_fast, "car.comfort_setting.front_wiper_work_interval", "0",
            R.drawable.ic_car_auto),
    WIPER_NORMAL(null, Kind.CHOICE, R.string.wiper_set_normal, WIPER_FAST.key, "1", R.drawable.ic_car_auto),
    WIPER_SLOW(null, Kind.CHOICE, R.string.wiper_set_slow, WIPER_FAST.key, "2", R.drawable.ic_car_auto),

    /**
     * Braking before a car or an obstacle ahead, not the one while parking. Off only on purpose: with a finger held on
     * the button, a tap the user has allowed or a question in the settings, and what it is at is the car's word alone.
     */
    BRAKE(BarPrefs.BRAKE, Kind.SWITCH, R.string.brake_title, "car.intelligent_driving_setting.fas.pcs_state", "1",
            R.drawable.ic_car_brake),

    /** The scale is the car's own, see CarControls.most; these are its ends on the F7. */
    VOLUME_MEDIA(BarPrefs.SOUND, R.string.volume_media, "sys.settings.audio.media_volume", 0, 39, R.drawable.ic_car_media),
    VOLUME_NAVI(BarPrefs.SOUND, R.string.volume_navi, "sys.settings.audio.navi_volume", 0, 39, R.drawable.ic_car_navi),
    VOLUME_VOICE(BarPrefs.SOUND, R.string.volume_voice, "sys.settings.audio.voice_volume", 5, 39, R.drawable.ic_car_voice),
    VOLUME_CALL(BarPrefs.SOUND, R.string.volume_call, "sys.settings.audio.phone_volume", 5, 39, R.drawable.ic_car_call),
    VOLUME_RING(BarPrefs.SOUND, R.string.volume_ring, "sys.settings.audio.ring_volume", 5, 39, R.drawable.ic_car_ring),
    /** The car's settings send 3 for "on". */
    DTS(BarPrefs.SOUND, Kind.SWITCH, R.string.sound_dts, "sys.settings.audio.sound_effect_dts_state", "3",
            R.drawable.ic_car_dts);

    /** In the order of the page with the sliders. */
    static final CarButton[] VOLUMES = {VOLUME_MEDIA, VOLUME_NAVI, VOLUME_VOICE, VOLUME_CALL, VOLUME_RING};

    enum Kind {
        /** One value of several: a tap sets it. */
        CHOICE,
        /** Two values, one of them 0; "on" is the one at which the button is bright. */
        SWITCH,
        /** 0 to "on", a tap goes one up and from the last one to 0, as on the car's climate screen. */
        LEVEL,
        /** One of the values after another, a tap takes the next; its name stands under the icon. */
        ROUND,
        /** A minus, the number and a plus. */
        STEP
    }

    /** Before the name of the setting that shows a button. None is shown until the user asks for it. */
    static final String SHOWN = "car_show_";

    /** Null for what has no place on the status bar. */
    final BarPrefs row;
    final Kind kind;
    final int title;
    /** Where the car tells the value. */
    final String key;
    /** Where it is written. */
    final String writeKey;
    final String on;
    final float min;
    final float max;
    final float step;
    /** Of a ROUND: what it goes through, and the names of these. */
    final String[] round;
    final int[] names;
    /** One for each cell on the bar; that of a number stands under it. */
    final int[] icons;

    CarButton(BarPrefs row, Kind kind, int title, String key, String on, int icon) {
        this(row, kind, title, key, key, on, null, null, 0, 0, 0, icon);
    }

    CarButton(BarPrefs row, int title, String key, String writeKey, float min, float max, float step, int icon) {
        this(row, Kind.STEP, title, key, writeKey, null, null, null, min, max, step, R.drawable.ic_car_minus, icon,
                R.drawable.ic_car_plus);
    }

    CarButton(BarPrefs row, int title, String key, float min, float max, int icon) {
        this(row, title, key, key, min, max, 1, icon);
    }

    CarButton(BarPrefs row, int title, String key, String[] round, int[] names, int icon) {
        this(row, Kind.ROUND, title, key, key, null, round, names, 0, 0, 0, icon);
    }

    CarButton(BarPrefs row, Kind kind, int title, String key, String writeKey, String on, String[] round,
            int[] names, float min, float max, float step, int... icons) {
        this.row = row;
        this.kind = kind;
        this.title = title;
        this.key = key;
        this.writeKey = writeKey;
        this.on = on;
        this.round = round;
        this.names = names;
        this.min = min;
        this.max = max;
        this.step = step;
        this.icons = icons;
    }

    String shownKey() {
        return SHOWN + name().toLowerCase(Locale.ROOT);
    }

    /** The other value of a SWITCH. */
    String off() {
        return "0".equals(on) ? "1" : "0";
    }

    /** Whether a ROUND or a SWITCH, or a CHOICE with the others of its key, has this value. */
    boolean has(String value) {
        if (kind == Kind.SWITCH) {
            return on.equals(value) || off().equals(value);
        }
        if (kind == Kind.ROUND) {
            return Arrays.asList(round).contains(value);
        }
        return Arrays.stream(values()).anyMatch(button -> button.key.equals(key) && button.on.equals(value));
    }

    /** The picture for the settings. */
    int icon() {
        return icons[icons.length / 2];
    }

    /** A word under the number on the bar in the place of the picture, 0 for none. */
    int mark() {
        return this == TEMP_DRIVER ? R.string.mark_driver : this == TEMP_PASSENGER ? R.string.mark_passenger : 0;
    }

    /** The name of a volume on its page, where the word "volume" would say nothing. */
    int shortTitle() {
        switch (this) {
            case VOLUME_MEDIA:
                return R.string.volume_media_short;
            case VOLUME_NAVI:
                return R.string.volume_navi_short;
            case VOLUME_VOICE:
                return R.string.volume_voice_short;
            case VOLUME_CALL:
                return R.string.volume_call_short;
            case VOLUME_RING:
                return R.string.volume_ring_short;
            default:
                return title;
        }
    }

    /** Where the car tells the ends of a volume, "[0,39]"; null for the others. */
    String rangeKey() {
        return Arrays.asList(VOLUMES).contains(this) ? key + "_range" : null;
    }

    static List<CarButton> of(BarPrefs row) {
        List<CarButton> found = new ArrayList<>();
        for (CarButton button : values()) {
            if (button.row == row) {
                found.add(button);
            }
        }
        return found;
    }

    /** What the car is asked to report. */
    static Set<String> keys() {
        Set<String> keys = new LinkedHashSet<>();
        for (CarButton button : values()) {
            keys.add(button.key);
            if (button.rangeKey() != null) {
                keys.add(button.rangeKey());
            }
        }
        return Collections.unmodifiableSet(keys);
    }
}
