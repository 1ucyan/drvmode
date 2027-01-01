package com.haval.modebar;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Smooth stones with the map between them: the more often a thing is needed, the larger its stone. A page behind
 * the first one is a large stone with the others around it, stones of one size for the apps, or five tall ones with a
 * wheel in each. The way back and home are the halves of one split stone in the lower corner of every page. Whatever is on is light, whatever is off
 * is slate.
 */
final class StonesSkin implements MenuSkin {
    private static final int SAND = 0xFFDCCFB8;
    private static final int MOSS = 0xFF7D8A69;
    private static final int SLATE = 0xFF51606D;
    private static final int CLAY = 0xFFC07A5C;
    private static final int COLD_CLAY = 0xFF75625A;
    private static final int MILK = 0xFFF0EBE0;
    private static final int GRAPHITE = 0xFF2E3236;
    private static final int RED = 0xFFB3322B;
    private static final int INK = 0xFF2A2620;

    private static final int WIDTH = 860;
    private static final int HEIGHT = 760;
    private static final float CENTRE_X = 400;
    private static final float CENTRE_Y = 366;
    private static final float CENTRE_RADIUS = 134;
    private static final float RING = 262;
    /** A finger may miss a stone by half of this. */
    private static final float SPACE = 12;
    /** Of half the way to the next stone of the ring: the shapes bulge past their radius. */
    private static final float REACH = 0.91f;

    /** The first page: x, y, radius and seed of every place, Stone.COUNT of them. */
    private static final float[][] PLACES = {
            {200, 372, 172, 0.6f},
            {494, 262, 112, 2},
            {512, 508, 118, 3.4f},
            {726, 392, 100, 4.4f},
            {340, 658, 84, 5},
            {300, 112, 84, 2.8f},
            {716, 610, 92, 0.2f},
            {104, 114, 82, 3.9f},
            {702, 164, 90, 1.4f}};

    private static final float HANDLE_RADIUS = 72;

    /** The split stones, of the way back and home and of the radio's search: the middle, half the size and the seed. */
    private static final float[] PAIR = {126, 664, 111, 68, 1.1f};
    private static final float[] SEARCH = {388, 652, 108, 66, 2.7f};
    /** The way back with the room around it, for the apps. */
    private static final float[] CORNER = {PAIR[0], PAIR[1], 122, 78};
    /** Next to the search: x, y, radius and seed. */
    private static final float[] PAUSE = {612, 634, 88, 5.2f};
    /** Under the wheels. */
    private static final float[] BELOW = {430, 668, 82, 2.2f};
    /** The free stone for one more app to the others. */
    private static final float FREE = 2 / 3f;
    /** Still large enough for a finger, however many apps there are. */
    private static final float FREE_LEAST = 48;
    /** The steps of a heater. */
    private static final int DOTS = 3;
    /** Half the width of the crack. */
    private static final float CRACK = 4.5f;

    /** The tall stones. */
    private static final float TALL_Y = 292;
    private static final float TALL_WIDE = 74;
    private static final float TALL_HIGH = 272;
    /** The wheel in each: the middle of its window and half the size of it, which is the radius of the wheel too. */
    private static final float WHEEL_Y = 346;
    private static final float WHEEL_WIDE = 51;
    private static final float WHEEL_HIGH = 176;
    /** From one number to the next along the wheel. */
    private static final float NUMBER = 58;

    private static final Shader WHEEL_LIGHT = new LinearGradient(0, WHEEL_Y - WHEEL_HIGH, 0, WHEEL_Y + WHEEL_HIGH,
            new int[] {0xFF4A4238, 0xFFA5987F, 0xFFEFE6D4, 0xFFDCCFB8, 0xFF8E826D, 0xFF3A342C},
            new float[] {0, 0.2f, 0.45f, 0.62f, 0.84f, 1}, Shader.TileMode.CLAMP);

    /** The widest a temperature gets: all of them have letters of one size. */
    private static final String WIDEST = "28.5°";
    /** The same for a frequency. */
    private static final String WIDEST_STATION = "108,0";

    private static final class Place {
        MenuItem item;
        float x;
        float y;
        float radius;
        /** Turns the shape: no two stones are alike. */
        float seed;
    }

    private final Typeface font;
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path window = new Path();
    private final LetterIcon letters;
    private final List<Place> stones = new ArrayList<>();

    StonesSkin(Context context) {
        Typeface found;
        try {
            found = context.getResources().getFont(R.font.nunito);
        } catch (Resources.NotFoundException e) {
            found = Typeface.SANS_SERIF;
        }
        font = found;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(font);
        letters = new LetterIcon(font);
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public int handleWidth(Side side) {
        return side == Side.FREE ? 184 : 116;
    }

    @Override
    public int handleHeight() {
        return 176;
    }

    @Override
    public float handleMiddle(Side side) {
        return side == Side.FREE ? 92 : side == Side.LEFT ? 26 : handleWidth(side) - 26;
    }

    @Override
    public float mainMiddle(boolean right) {
        return right ? WIDTH - PLACES[0][0] : PLACES[0][0];
    }

    @Override
    public void arrange(List<MenuItem> items, boolean right) {
        stones.clear();
        for (MenuItem item : items) {
            Place stone = new Place();
            stone.item = item;
            boolean mirrored = right;
            switch (item.role) {
                case STONE:
                    float[] place = PLACES[item.slot];
                    put(stone, place[0], place[1], place[2], place[3]);
                    break;
                case CENTRE:
                    put(stone, CENTRE_X, CENTRE_Y, CENTRE_RADIUS, 3.4f);
                    break;
                case WHEEL:
                    put(stone, WIDTH * (item.slot + 0.5f) / item.of, TALL_Y, TALL_WIDE, item.slot * 1.3f + 0.4f);
                    mirrored = false;
                    break;
                case APP:
                    AppSpread spread = AppSpread.of(item.of, WIDTH, HEIGHT, CORNER);
                    put(stone, spread.at[item.slot][0], spread.at[item.slot][1],
                            item.kind == MenuItem.Kind.EMPTY ? Math.max(FREE_LEAST, spread.radius * FREE) : spread.radius, item.slot * 1.7f + 1);
                    break;
                case BELOW:
                    put(stone, BELOW[0], BELOW[1], BELOW[2], BELOW[3]);
                    break;
                case PAUSE:
                    put(stone, PAUSE[0], PAUSE[1], PAUSE[2], PAUSE[3]);
                    break;
                case BACK:
                case HOME:
                case SEEK_DOWN:
                case SEEK_UP:
                    // Back and down are on the left on either side of the screen, as on Android's own bar.
                    float[] pair = pair(item);
                    float middle = right ? WIDTH - pair[0] : pair[0];
                    put(stone, middle + (isLeft(item) ? -1 : 1) * pair[2] / 2, pair[1], pair[2] / 2, pair[4]);
                    mirrored = false;
                    break;
                default:
                    // The ring is open towards the way back.
                    double part = 2 * Math.PI / (item.of + 1);
                    double angle = 0.75 * Math.PI + part * (item.slot + 1);
                    put(stone, CENTRE_X + (float) (RING * Math.cos(angle)), CENTRE_Y + (float) (RING * Math.sin(angle)),
                            (float) Math.min(94, RING * Math.sin(part / 2) * REACH), (item.slot + 1) * 1.7f + 1);
                    break;
            }
            if (mirrored) {
                stone.x = WIDTH - stone.x;
            }
            stones.add(stone);
        }
    }

    /** The split stone it is a half of, or null. */
    private static float[] pair(MenuItem item) {
        switch (item.role) {
            case BACK:
            case HOME:
                return PAIR;
            case SEEK_DOWN:
            case SEEK_UP:
                return SEARCH;
            default:
                return null;
        }
    }

    private static boolean isLeft(MenuItem item) {
        return item.role == MenuItem.Role.BACK || item.role == MenuItem.Role.SEEK_DOWN;
    }

    private static void put(Place stone, float x, float y, float radius, float seed) {
        stone.x = x;
        stone.y = y;
        stone.radius = radius;
        stone.seed = seed;
    }

    @Override
    public MenuItem at(float x, float y) {
        for (Place stone : stones) {
            float dx = Math.abs(x - stone.x);
            float dy = Math.abs(y - stone.y);
            // A little more than the stone: a finger in a moving car.
            float[] pair = pair(stone.item);
            if (pair != null ? dx <= stone.radius && dy <= pair[3] + SPACE / 2
                    : stone.item.kind == MenuItem.Kind.WHEEL ? dx <= stone.radius + SPACE / 2 && dy <= TALL_HIGH
                    : Math.hypot(dx, dy) <= stone.radius + SPACE / 2) {
                return stone.item;
            }
        }
        return null;
    }

    @Override
    public int direction(MenuItem item, float x, float y) {
        for (Place stone : stones) {
            if (stone.item == item) {
                return y < stone.y ? 1 : -1;
            }
        }
        return 0;
    }

    @Override
    public float rolled(float up) {
        return up / NUMBER;
    }

    @Override
    public int numberAt(float y) {
        double part = (y - WHEEL_Y) / WHEEL_HIGH;
        // The icon and the name are not a part of it.
        return Math.abs(part) > 0.97 ? 0 : (int) Math.round(Math.asin(part) * WHEEL_HIGH / NUMBER);
    }

    @Override
    public void draw(Canvas canvas, MenuItem pressed) {
        for (Place stone : stones) {
            if (pair(stone.item) != null) {
                half(canvas, stone, stone.item == pressed);
            } else if (stone.item.kind == MenuItem.Kind.WHEEL) {
                tall(canvas, stone);
            } else if (stone.item.kind == MenuItem.Kind.EMPTY) {
                hollow(canvas, stone, stone.item == pressed);
            } else {
                draw(canvas, stone, stone.item == pressed);
            }
        }
    }

    private void draw(Canvas canvas, Place stone, boolean pressed) {
        MenuItem item = stone.item;
        int colour = colour(item);
        canvas.save();
        if (pressed) {
            canvas.scale(0.95f, 0.95f, stone.x, stone.y);
        }
        body(canvas, shape(stone.x, stone.y, stone.radius, stone.seed), stone.x, stone.y, stone.radius, colour);
        int ink = Color.luminance(colour) > 0.5f ? INK : Color.WHITE;
        float r = stone.radius;
        int alpha = item.ready ? 255 : 110;
        if (item.arrows) {
            arrow(canvas, stone.x, stone.y - r * 0.66f, -r * 0.07f, ink, alpha);
            arrow(canvas, stone.x, stone.y + r * 0.7f, r * 0.07f, ink, alpha);
            number(canvas, item.value, WIDEST_STATION, stone.x, stone.y - r * 0.1f, r * 0.56f, 300, r * 1.4f, ink, alpha);
            if (item.name != null) {
                words(canvas, item.name, stone.x, stone.y + r * 0.34f, 25, 600, r * 1.46f, ink, alpha * 8 / 10);
            }
        } else if (item.icon == null && item.about == MenuItem.About.STATION) {
            // Its name, if it has one, and the frequency under it.
            if (item.name == null) {
                words(canvas, item.value, stone.x, stone.y, r * 0.42f, 500, r * 1.5f, ink, alpha);
            } else {
                words(canvas, item.name, stone.x, stone.y - r * 0.12f, Math.min(28, r * 0.31f), 700, r * 1.6f, ink, alpha);
                words(canvas, item.value, stone.x, stone.y + r * 0.3f, Math.min(24, r * 0.27f), 500, r * 1.3f, ink,
                        alpha * 8 / 10);
            }
        } else if (item.kind == MenuItem.Kind.STEP) {
            boolean large = r > CENTRE_RADIUS;
            float reach = r * (large ? 0.64f : 0.68f);
            float half = r * (large ? 0.09f : 0.12f);
            fill.setColor(ink);
            fill.setAlpha(alpha);
            float thick = large ? 4 : r < 100 ? 3.6f : 5;
            canvas.drawRect(stone.x - half, stone.y - reach - thick / 2, stone.x + half, stone.y - reach + thick / 2, fill);
            canvas.drawRect(stone.x - thick / 2, stone.y - reach - half, stone.x + thick / 2, stone.y - reach + half, fill);
            canvas.drawRect(stone.x - half, stone.y + reach - thick / 2, stone.x + half, stone.y + reach + thick / 2, fill);
            if (item.name != null) {
                // Whose temperature it is stands in words under it.
                number(canvas, item.value, WIDEST, stone.x, stone.y - r * 0.1f, r * (large ? 0.6f : 0.52f),
                        large ? 250 : 400, r * 1.42f, ink, alpha);
                words(canvas, item.name, stone.x, stone.y + r * 0.34f, Math.max(20, r * 0.17f), 600, r * 1.4f, ink,
                        alpha * 8 / 10);
            } else {
                icon(canvas, item, stone.x - r * 0.34f, stone.y, r * 0.5f, ink, alpha);
                words(canvas, item.value, stone.x + r * 0.34f, stone.y, r * 0.52f, 400, r * 0.62f, ink, alpha);
            }
        } else if (item.kind == MenuItem.Kind.LEVEL && item.name != null) {
            // Whose seat it is, and the step in dots, as on the status bar.
            icon(canvas, item, stone.x, stone.y - r * 0.28f, r * 0.72f, ink, alpha);
            words(canvas, item.name, stone.x, stone.y + r * 0.32f, Math.min(28, r * 0.26f), 600, r * 1.5f, ink, alpha);
            dots(canvas, stone.x, stone.y + r * 0.64f, r * 0.055f, Integer.parseInt(item.value), ink, alpha);
        } else if (item.dots >= 0) {
            icon(canvas, item, stone.x, stone.y - r * 0.14f, r * 0.84f, ink, alpha);
            dots(canvas, stone.x, stone.y + r * 0.56f, r * 0.06f, item.dots, ink, alpha);
        } else if (item.name != null && item.value != null) {
            // A section: its picture, what it is at and its name.
            icon(canvas, item, stone.x, stone.y - r * 0.4f, r * 0.58f, ink, alpha);
            words(canvas, item.value, stone.x, stone.y + r * 0.14f, r * 0.32f, 500, r * 1.5f, ink, alpha);
            words(canvas, item.name, stone.x, stone.y + r * 0.5f, Math.min(28, r * 0.25f), 600, r * 1.44f, ink,
                    alpha * 85 / 100);
        } else {
            String under = item.name != null ? item.name : item.value;
            boolean number = item.name == null;
            float size = r * (under == null ? 0.9f : 0.74f);
            float y = stone.y - (under == null ? 0 : r * 0.2f);
            icon(canvas, item, stone.x, y, size, ink, alpha);
            if (under != null) {
                words(canvas, under, stone.x, stone.y + r * (number ? 0.52f : 0.44f), number ? r * 0.36f
                        : Math.min(30, r * 0.27f), number ? 500 : 600, r * 1.42f, ink, alpha);
            }
        }
        canvas.restore();
    }

    private void dots(Canvas canvas, float x, float y, float radius, int lit, int ink, int alpha) {
        fill.setColor(ink);
        for (int i = 0; i < DOTS; i++) {
            fill.setAlpha(i < lit ? alpha : alpha * 3 / 10);
            canvas.drawCircle(x + (i - (DOTS - 1) / 2f) * radius * 4, y, radius, fill);
        }
        fill.setAlpha(255);
    }

    /** One half of a split stone; the light falls on both as on one. */
    private void half(Canvas canvas, Place stone, boolean pressed) {
        MenuItem item = stone.item;
        boolean left = isLeft(item);
        float[] pair = pair(item);
        float wide = pair[2];
        float high = pair[3];
        float y = stone.y;
        float x = stone.x + (left ? 1 : -1) * wide / 2;
        float edge = x + (left ? -CRACK : CRACK);
        float far = x + (left ? -2 : 2) * wide;
        float top = y - high * 1.5f;
        float bottom = y + high * 1.5f;
        Path side = new Path();
        side.moveTo(edge + 6, top);
        side.cubicTo(edge - 8, y - high * 0.4f, edge + 9, y + high * 0.1f, edge - 5, bottom);
        side.lineTo(far, bottom);
        side.lineTo(far, top);
        side.close();
        Path shape = pebble(x, y, wide, high, stone.seed);
        shape.op(side, Path.Op.INTERSECT);
        int colour = item.role == MenuItem.Role.HOME ? SAND : colour(item);
        int ink = Color.luminance(colour) > 0.5f ? INK : Color.WHITE;
        canvas.save();
        if (pressed) {
            canvas.scale(0.95f, 0.95f, stone.x, y);
        }
        body(canvas, shape, x, y, wide, colour);
        float middle = stone.x + (left ? 2 : -2);
        if (pair == SEARCH) {
            // The arrow on the side it goes to.
            float way = left ? 1 : -1;
            icon(canvas, item, middle, y - way * 15, 44, ink, 255);
            arrow(canvas, middle, y + way * 31, way * 8, ink, 255);
        } else {
            icon(canvas, item, middle, y, 50, ink, 255);
        }
        canvas.restore();
    }

    /** A tall stone: the icon, the name and the wheel. */
    private void tall(Canvas canvas, Place stone) {
        MenuItem item = stone.item;
        int alpha = item.ready ? 255 : 110;
        body(canvas, pebble(stone.x, stone.y, TALL_WIDE, TALL_HIGH, stone.seed), stone.x, stone.y, TALL_HIGH, SLATE);
        float top = stone.y - TALL_HIGH;
        icon(canvas, item, stone.x, top + 60, 54, Color.WHITE, alpha);
        words(canvas, item.name, stone.x, top + 112, 22, 600, TALL_WIDE * 1.8f, Color.WHITE, alpha);
        wheel(canvas, stone);
    }

    @Override
    public void drawWheel(Canvas canvas, MenuItem item) {
        for (Place stone : stones) {
            if (stone.item == item) {
                wheel(canvas, stone);
            }
        }
    }

    /** The front of a wheel that lies across: what is on it gets lower and fainter towards the edges. */
    private void wheel(Canvas canvas, Place stone) {
        MenuItem item = stone.item;
        float x = stone.x;
        canvas.save();
        window.rewind();
        window.addRoundRect(x - WHEEL_WIDE, WHEEL_Y - WHEEL_HIGH, x + WHEEL_WIDE, WHEEL_Y + WHEEL_HIGH, 24, 24,
                Path.Direction.CW);
        canvas.clipPath(window);
        light.setColor(Color.BLACK);
        light.setShader(WHEEL_LIGHT);
        canvas.drawPath(window, light);
        light.setShader(null);
        // Notches at both sides, at every number and between them.
        int first = (int) Math.ceil(item.turned * 2) - 10;
        for (int half = first; half < first + 20; half++) {
            double angle = (half / 2.0 - item.turned) * NUMBER / WHEEL_HIGH;
            if (Math.abs(angle) < 1.45) {
                float y = WHEEL_Y + (float) (WHEEL_HIGH * Math.sin(angle));
                float thick = (float) (4 * Math.cos(angle));
                float length = half % 2 == 0 ? 13 : 8;
                fill.setColor(INK);
                fill.setAlpha((int) (120 * Math.cos(angle)));
                canvas.drawRect(x - WHEEL_WIDE, y - thick / 2, x - WHEEL_WIDE + length, y + thick / 2, fill);
                canvas.drawRect(x + WHEEL_WIDE - length, y - thick / 2, x + WHEEL_WIDE, y + thick / 2, fill);
            }
        }
        if (item.ready) {
            fill.setColor(0x4DFFFFFF);
            canvas.drawRect(x - WHEEL_WIDE, WHEEL_Y - NUMBER / 2, x + WHEEL_WIDE, WHEEL_Y + NUMBER / 2, fill);
            int near = Math.round(item.turned);
            for (int number = Math.max(item.least, near - 4); number <= Math.min(item.most, near + 4); number++) {
                double angle = (number - item.turned) * NUMBER / WHEEL_HIGH;
                if (Math.abs(angle) < 1.4) {
                    float flat = (float) Math.cos(angle);
                    float close = Math.max(0, 1 - Math.abs(number - item.turned));
                    canvas.save();
                    canvas.translate(x, WHEEL_Y + (float) (WHEEL_HIGH * Math.sin(angle)));
                    canvas.scale(1, flat);
                    words(canvas, String.valueOf(number), 0, 0, 30 + 16 * close, 500 + Math.round(3 * close) * 100, 74, INK,
                            (int) (255 * flat * (0.62f + 0.38f * close)));
                    canvas.restore();
                }
            }
            // The mark at both sides.
            for (int way : new int[] {-1, 1}) {
                Path mark = new Path();
                float edge = x + way * WHEEL_WIDE;
                mark.moveTo(edge, WHEEL_Y - 11);
                mark.lineTo(edge - way * 13, WHEEL_Y);
                mark.lineTo(edge, WHEEL_Y + 11);
                mark.close();
                fill.setColor(CLAY);
                canvas.drawPath(mark, fill);
            }
        } else {
            words(canvas, item.value, x, WHEEL_Y, 40, 500, 74, INK, 150);
        }
        canvas.restore();
        light.setStyle(Paint.Style.STROKE);
        light.setStrokeWidth(3);
        light.setColor(0x59000000);
        canvas.drawPath(window, light);
        light.setStyle(Paint.Style.FILL);
    }

    /** A free place, for the user to put something on. */
    private void hollow(Canvas canvas, Place stone, boolean pressed) {
        MenuItem item = stone.item;
        float r = stone.radius;
        fill.setColor(0x732E3236);
        Path shape = shape(stone.x, stone.y, r - 3, stone.seed);
        canvas.drawPath(shape, fill);
        light.setShader(null);
        light.setStyle(Paint.Style.STROKE);
        light.setStrokeWidth(3);
        light.setColor(pressed ? 0xFFFFFFFF : 0x99FFFFFF);
        light.setPathEffect(new DashPathEffect(new float[] {13, 10}, 0));
        canvas.drawPath(shape, light);
        light.setPathEffect(null);
        light.setStrokeWidth(item.name == null ? 3 : 5);
        float arm = item.name == null ? 17 : r * 0.24f;
        float y = stone.y - (item.name == null ? 0 : r * 0.16f);
        canvas.drawLine(stone.x - arm, y, stone.x + arm, y, light);
        canvas.drawLine(stone.x, y - arm, stone.x, y + arm, light);
        light.setStyle(Paint.Style.FILL);
        if (item.name != null) {
            words(canvas, item.name, stone.x, stone.y + r * 0.44f, Math.min(30, r * 0.27f), 600, r * 1.42f, Color.WHITE,
                    220);
        }
    }

    private static int colour(MenuItem item) {
        if (item.about != null) {
            switch (item.about) {
                case DRIVER:
                    return SAND;
                case RADIO:
                    return SAND;
                case STATION:
                    return item.on ? CLAY : SLATE;
                case DANGER:
                    return RED;
                case MODES:
                    return MOSS;
                case APPS:
                    return GRAPHITE;
                default:
                    return SLATE;
            }
        }
        switch (item.kind) {
            case LEVEL:
                return item.on ? CLAY : COLD_CLAY;
            case SWITCH:
                return item.on ? MILK : SLATE;
            case STEP:
                return SLATE;
            default:
                return MILK;
        }
    }

    /** The stone itself: its shadow, its colour and the light from above. */
    private void body(Canvas canvas, Path shape, float x, float y, float radius, int colour) {
        fill.setColor(colour);
        fill.setShadowLayer(14, 0, 9, 0x6B000000);
        canvas.drawPath(shape, fill);
        fill.clearShadowLayer();
        light.setColor(Color.BLACK);
        light.setShader(new RadialGradient(x - radius * 0.28f, y - radius * 0.44f, radius * 1.7f,
                new int[] {0x33FFFFFF, 0x00FFFFFF, 0x00000000, 0x29000000}, new float[] {0, 0.55f, 0.55f, 1},
                Shader.TileMode.CLAMP));
        canvas.drawPath(shape, light);
    }

    /** A circle pressed in here and there, through eight points. */
    private static Path shape(float x, float y, float radius, float seed) {
        return outline(x, y, radius * 1.02f, radius * 0.98f, 8, 1, 1, 0.19f, seed);
    }

    /** The same for a long stone: nearer to a rectangle, and pressed in less. */
    private static Path pebble(float x, float y, float wide, float high, float seed) {
        return outline(x, y, wide, high, 12, 0.72f, 0.7f, 0.17f, seed);
    }

    /**
     * @param power how round it is: 1 is an ellipse, less is nearer to a rectangle
     * @param dents how far it is pressed in
     */
    private static Path outline(float x, float y, float wide, float high, int count, float power, float dents,
            float bend, float seed) {
        float[][] points = new float[count][2];
        for (int i = 0; i < count; i++) {
            double angle = i * 2 * Math.PI / count;
            double reach = 1 + dents * (0.045 * Math.sin(2 * angle + seed) + 0.03 * Math.sin(3 * angle + seed * 2.3));
            points[i][0] = x + (float) (wide * reach * rounded(Math.cos(angle), power));
            points[i][1] = y + (float) (high * reach * rounded(Math.sin(angle), power));
        }
        Path path = new Path();
        path.moveTo(points[0][0], points[0][1]);
        for (int i = 0; i < count; i++) {
            float[] before = points[(i + count - 1) % count];
            float[] from = points[i];
            float[] to = points[(i + 1) % count];
            float[] after = points[(i + 2) % count];
            path.cubicTo(from[0] + (to[0] - before[0]) * bend, from[1] + (to[1] - before[1]) * bend,
                    to[0] - (after[0] - from[0]) * bend, to[1] - (after[1] - from[1]) * bend, to[0], to[1]);
        }
        path.close();
        return path;
    }

    private static double rounded(double part, float power) {
        return Math.signum(part) * Math.pow(Math.abs(part), power);
    }

    private void icon(Canvas canvas, MenuItem item, float x, float y, float size, int ink, int alpha) {
        Drawable icon = item.icon;
        if (icon == null) {
            return;
        }
        float wide = icon.getIntrinsicWidth() <= 0 ? 1 : icon.getIntrinsicWidth() / (float) icon.getIntrinsicHeight();
        // A/C and SYNC: letters of one height.
        float height = wide > 1 ? size * 0.4f : size;
        float width = height * wide;
        icon.setBounds(Math.round(x - width / 2), Math.round(y - height / 2), Math.round(x + width / 2),
                Math.round(y + height / 2));
        if (!item.ownColours) {
            icon.setColorFilter(ink, PorterDuff.Mode.SRC_IN);
        }
        icon.setAlpha(alpha);
        if (item.letter == null) {
            icon.draw(canvas);
        } else {
            letters.draw(canvas, icon, item.letter, x, y, size, ink, alpha);
        }
    }

    /** The arrow points up for a height below zero. */
    private void arrow(Canvas canvas, float x, float y, float height, int ink, int alpha) {
        float half = Math.abs(height) * 1.9f;
        light.setShader(null);
        light.setStyle(Paint.Style.STROKE);
        light.setStrokeCap(Paint.Cap.ROUND);
        light.setStrokeJoin(Paint.Join.ROUND);
        light.setStrokeWidth(4.5f);
        light.setColor(ink);
        light.setAlpha(alpha);
        Path path = new Path();
        path.moveTo(x - half, y - height);
        path.lineTo(x, y + height);
        path.lineTo(x + half, y - height);
        canvas.drawPath(path, light);
        light.setStyle(Paint.Style.FILL);
        light.setAlpha(255);
    }

    /** Letters of one size, whatever the number is: the widest one has to fit. */
    private void number(Canvas canvas, String line, String widest, float x, float y, float size, int weight, float room, int ink,
            int alpha) {
        text.setTextSize(size);
        text.setFontVariationSettings("'wght' " + weight);
        float fits = Math.min(size, size * room / text.measureText(widest));
        words(canvas, line, x, y, fits, weight, room * 1.02f, ink, alpha);
    }

    /** One line around the middle given, made smaller or cut to fit the room. */
    private void words(Canvas canvas, String line, float x, float y, float size, int weight, float room, int ink,
            int alpha) {
        text.setTextSize(size);
        text.setFontVariationSettings("'wght' " + weight);
        text.setColor(ink);
        text.setAlpha(alpha);
        float wide = text.measureText(line);
        if (wide > room) {
            text.setTextSize(Math.max(size * 0.72f, size * room / wide));
            line = TextUtils.ellipsize(line, text, room, TextUtils.TruncateAt.END).toString();
        }
        canvas.drawText(line, x, y + text.getTextSize() * 0.35f, text);
    }

    @Override
    public void drawHandle(Canvas canvas, MenuItem widget, Side side, boolean pressed, boolean carried) {
        float x = handleMiddle(side);
        float y = handleHeight() / 2f - 4;
        boolean free = side == Side.FREE;
        canvas.save();
        if (pressed || carried) {
            float size = carried ? 1.05f : 0.95f;
            canvas.scale(size, size, x, y);
        }
        int colour = colour(widget);
        body(canvas, shape(x, y, HANDLE_RADIUS, 1), x, y, HANDLE_RADIUS, colour);
        int ink = Color.luminance(colour) > 0.5f ? INK : Color.WHITE;
        int alpha = widget.ready ? 255 : 110;
        // At an edge: the room between it and that of the stone.
        float middle = free ? x : side == Side.LEFT ? x + 19 : x - 19;
        float room = free ? 116 : 80;
        if (widget.icon == null && widget.name != null) {
            // The radio: the frequency and the name of the station.
            number(canvas, widget.value, WIDEST_STATION, middle, y - 10, free ? 46 : 36, 450, room, ink, alpha);
            words(canvas, widget.name, middle, y + (free ? 27 : 22), free ? 21 : 19, 600, free ? room : 72, ink, alpha * 85 / 100);
        } else if (widget.icon == null || widget.kind == MenuItem.Kind.STEP && widget.name != null) {
            number(canvas, widget.value, WIDEST, middle, y, free ? 50 : 40, 450, room, ink, alpha);
        } else if (widget.dots >= 0) {
            icon(canvas, widget, middle, y - (free ? 10 : 8), free ? 60 : 50, ink, alpha);
            dots(canvas, middle, y + (free ? 35 : 30), free ? 4.5f : 4, widget.dots, ink, alpha);
        } else if (widget.value == null || widget.kind == MenuItem.Kind.LEVEL && !widget.on) {
            icon(canvas, widget, middle, y, free ? 68 : 56, ink, alpha);
        } else {
            icon(canvas, widget, middle, y - (free ? 20 : 18), free ? 50 : 44, ink, alpha);
            words(canvas, widget.value, middle, y + (free ? 32 : 28), free ? 36 : 32, 500, room, ink, alpha);
        }
        canvas.restore();
    }
}
