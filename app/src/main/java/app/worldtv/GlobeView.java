package app.worldtv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A 3D globe for picking a country with a TV remote.
 *
 * The arrow keys hop to the nearest country in that direction (rather than spinning freely, which
 * makes small countries impossible to hit), and the globe turns and zooms to centre it.
 * Country shapes come from Natural Earth (public domain), simplified into assets/countries.json.
 */
final class GlobeView extends View {

    interface Listener {
        void onSelectionChanged(Country c);
    }

    static final class Country {
        final String code, name;
        final double lon, lat, radiusDeg;
        // Ring points as unit vectors (x, y, z), so rotating the globe needs no trigonometry per point.
        final float[][] px, py, pz;
        final double lx, ly, lz; // label point as a unit vector
        Group group;             // the menu entry for this country in the current mode, or null

        Country(String code, String name, double lon, double lat, double radiusDeg, float[][] px, float[][] py, float[][] pz) {
            this.code = code;
            this.name = name;
            this.lon = lon;
            this.lat = lat;
            this.radiusDeg = radiusDeg;
            this.px = px;
            this.py = py;
            this.pz = pz;
            double la = Math.toRadians(lat), lo = Math.toRadians(lon);
            lx = Math.cos(la) * Math.cos(lo);
            ly = Math.cos(la) * Math.sin(lo);
            lz = Math.sin(la);
        }
    }

    private static final int OCEAN_IN = 0xFF1B3C63, OCEAN_OUT = 0xFF0A1729, LAND = 0xFF4F7CA8,
            LAND_EMPTY = 0xFF22303F, BORDER = 0x66C9D6E3, SELECTED = Palette.ACCENT, GLOW = Palette.EDGE,
            EXPLORED = Palette.RADIO;

    private final List<Country> countries = new ArrayList<>();
    private final Map<String, Country> byCode = new HashMap<>();
    private Country selected;
    /** The hops that led here, newest last: the opposite arrow goes back along them. Forgotten at a jump. */
    private final ArrayDeque<Hop> trail = new ArrayDeque<>();
    private static final int TRAIL_MAX = 100;

    private static final class Hop {
        final Country from;
        final int dir;

        Hop(Country from, int dir) {
            this.from = from;
            this.dir = dir;
        }
    }

    private Listener listener;
    /** Countries drawn in a highlight colour (the ones you've tuned in to, opened from Stats). */
    private final Map<String, Integer> ranks = new HashMap<>();
    private List<Map.Entry<String, Long>> ranking = java.util.Collections.emptyList();
    private String[] labels = new String[0];
    private float[] labelX = new float[0], labelY = new float[0];
    private final Paint rankText = new Paint(Paint.ANTI_ALIAS_FLAG);

    private double viewLon, viewLat, zoom = 1;
    private double fromLon, fromLat, fromZoom, toLon, toLat, toZoom;
    /** Where the globe's centre (so the chosen country) sits, from the view's centre, in pixels: the middle of what the panels leave free. */
    private float shiftX, shiftY, fromShiftX, fromShiftY, toShiftX, toShiftY;
    /** The panels drawn over the globe, and the part of the view they leave free as last aimed at. */
    private View[] covers = new View[0];
    private final Rect free = new Rect(), aimedAt = new Rect();
    /** Whether the globe has been drawn since it last jumped (no animation): moving it then is seen, so it glides. */
    private boolean drawnSinceJump;
    private final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ocean = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] stars;
    private final RadialGradient oceanShader = new RadialGradient(-0.35f, -0.4f, 1.5f, OCEAN_IN, OCEAN_OUT, Shader.TileMode.CLAMP);
    private final RadialGradient glowShader = new RadialGradient(0f, 0f, 1.12f, new int[]{GLOW, GLOW, 0x00000000},
            new float[]{0f, 0.89f, 1f}, Shader.TileMode.CLAMP);
    private final Matrix shaderMatrix = new Matrix();
    private float shaderR = -1, shaderCx, shaderCy;
    private volatile boolean loaded;

    GlobeView(Context ctx) {
        super(ctx);
        setFocusable(true);
        setFocusableInTouchMode(true);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(BORDER);
        grid.setStyle(Paint.Style.STROKE);
        grid.setColor(0x1FFFFFFF);
        marker.setStyle(Paint.Style.STROKE);
        marker.setColor(Color.WHITE);
        rankText.setTextAlign(Paint.Align.CENTER);
        rankText.setFakeBoldText(true);
        rankText.setColor(Color.WHITE);
        star.setColor(0xFFFFFFFF);
        ocean.setShader(oceanShader);
        glow.setShader(glowShader);
        Random r = new Random(7);
        stars = new float[180 * 3];
        for (int i = 0; i < stars.length; i += 3) {
            stars[i] = r.nextFloat();
            stars[i + 1] = r.nextFloat();
            stars[i + 2] = 0.15f + r.nextFloat() * 0.6f;
        }
        anim.setDuration(550);
        anim.setInterpolator(new DecelerateInterpolator(2f));
        anim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            double dLon = wrap180(toLon - fromLon);
            viewLon = wrap180(fromLon + dLon * t);
            viewLat = fromLat + (toLat - fromLat) * t;
            zoom = fromZoom + (toZoom - fromZoom) * t;
            shiftX = fromShiftX + (toShiftX - fromShiftX) * t;
            shiftY = fromShiftY + (toShiftY - fromShiftY) * t;
            invalidate();
        });
    }

    /**
     * The panels laid over the globe (siblings in the same parent). The chosen country is centred, and zoomed to fit,
     * in the largest part of the view beside, above or below the one showing, from its real laid-out bounds; when that
     * panel's size changes, the globe moves along.
     */
    void setCovers(View... panels) {
        covers = panels;
        for (View p : panels) {
            p.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (selected != null && getWidth() > 0 && !freeArea().equals(aimedAt)) select(selected, isShown() && drawnSinceJump, false);
            });
        }
    }

    /** The view's size, or a TV screen's before it is laid out. */
    private int w() {
        return getWidth() > 0 ? getWidth() : 1920;
    }

    private int h() {
        return getHeight() > 0 ? getHeight() : 1080;
    }

    /** The largest rectangle of the view that the showing panel leaves free (the whole view when none shows). */
    Rect freeArea() {
        int w = w(), h = h();
        free.set(0, 0, w, h);
        for (View p : covers) {
            if (p.getVisibility() != VISIBLE || p.getWidth() == 0) continue;
            int l = p.getLeft() - getLeft(), t = p.getTop() - getTop(), r = p.getRight() - getLeft(), b = p.getBottom() - getTop();
            // Right of it, left of it, below, above: the one with the longest shorter side (the country fits that).
            int right = Math.min(w - r, h), left = Math.min(l, h), below = Math.min(w, h - b), above = Math.min(w, t);
            int best = Math.max(Math.max(right, left), Math.max(below, above));
            if (best == right) free.set(r, 0, w, h);
            else if (best == left) free.set(0, 0, l, h);
            else if (best == below) free.set(0, b, w, h);
            else free.set(0, 0, w, t);
            break;
        }
        return free;
    }

    /** A new size (the screen turned, a window resized): aimed again at what's free now. */
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (selected != null && !freeArea().equals(aimedAt)) select(selected, false, false);
    }

    void setListener(Listener l) {
        listener = l;
    }

    @Override
    protected void onDetachedFromWindow() {
        anim.cancel();
        super.onDetachedFromWindow();
    }

    boolean isLoaded() {
        return loaded;
    }

    /** Loads the bundled country shapes. Thread-safe and idempotent; only the first call does any work. */
    synchronized void load() throws Exception {
        if (loaded) return;
        byte[] bytes;
        try (InputStream in = getContext().getAssets().open("countries.json")) {
            bytes = Util.readAll(in, 16 * 1024 * 1024);
        }
        List<Country> parsed = new ArrayList<>();
        Map<String, Country> map = new HashMap<>();
        JSONArray a = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            JSONArray rings = o.getJSONArray("p");
            float[][] px = new float[rings.length()][], py = new float[rings.length()][], pz = new float[rings.length()][];
            for (int r = 0; r < rings.length(); r++) {
                JSONArray ring = rings.getJSONArray(r);
                int n = ring.length() / 2;
                px[r] = new float[n];
                py[r] = new float[n];
                pz[r] = new float[n];
                for (int k = 0; k < n; k++) {
                    double lo = Math.toRadians(ring.getInt(2 * k) / 100.0), la = Math.toRadians(ring.getInt(2 * k + 1) / 100.0);
                    px[r][k] = (float) (Math.cos(la) * Math.cos(lo));
                    py[r][k] = (float) (Math.cos(la) * Math.sin(lo));
                    pz[r][k] = (float) Math.sin(la);
                }
            }
            Country c = new Country(o.getString("c"), o.getString("n"), o.getDouble("x"), o.getDouble("y"),
                    o.getDouble("r"), px, py, pz);
            parsed.add(c);
            map.put(c.code, c);
        }
        countries.clear();
        countries.addAll(parsed);
        byCode.clear();
        byCode.putAll(map);
        loaded = true;
    }

    /** Links each country to its menu entry for the current mode; countries without one are dimmed and skipped. */
    void setGroups(Map<String, Group> groupsByIsoCode) {
        for (Country c : countries) c.group = groupsByIsoCode.get(c.code);
        if (selected != null && selected.group == null) selected = null;
        invalidate();
    }

    void setRanking(List<Map.Entry<String, Long>> ordered) {
        ranking = ordered;
        ranks.clear();
        labels = new String[ordered.size()];
        labelX = new float[ordered.size()];
        labelY = new float[ordered.size()];
        for (int i = 0; i < ordered.size(); i++) {
            ranks.put(ordered.get(i).getKey(), i + 1);
            labels[i] = Integer.toString(i + 1);
        }
        invalidate();
    }

    int rank(String code) {
        return ranks.getOrDefault(code, 0);
    }

    long timeAt(int rank) {
        return ranking.get(rank - 1).getValue();
    }

    boolean hasAnyCountry() {
        for (Country c : countries) if (c.group != null) return true;
        return false;
    }

    Country selected() {
        return selected;
    }

    /** Whether the globe has this country and it can be chosen in this mode. */
    boolean selectable(String code) {
        Country c = byCode.get(code);
        return c != null && c.group != null;
    }

    /** Selects a country by ISO code (falling back to any available one) and turns the globe to it. */
    void selectCode(String code, boolean animate) {
        Country c = byCode.get(code);
        if (c == null || c.group == null) c = selected;
        if (c == null) {
            for (Country k : countries) if (k.group != null) { c = k; break; }
        }
        trail.clear();
        if (c != null) select(c, animate, true);
    }

    /** Turns to c; tell says whether it's a new choice (the listener hears it) or the same one re-aimed after a panel moved. */
    private void select(Country c, boolean animate, boolean tell) {
        selected = c;
        Rect area = freeArea();
        aimedAt.set(area);
        double tLon = c.lon, tLat = Math.max(-75, Math.min(75, c.lat));
        double tZoom = targetZoom(c, area);
        float tShiftX = area.exactCenterX() - w() / 2f, tShiftY = area.exactCenterY() - h() / 2f;
        anim.cancel();
        if (animate && getWidth() > 0) {
            fromLon = viewLon;
            fromLat = viewLat;
            fromZoom = zoom;
            fromShiftX = shiftX;
            fromShiftY = shiftY;
            toLon = tLon;
            toLat = tLat;
            toZoom = tZoom;
            toShiftX = tShiftX;
            toShiftY = tShiftY;
            anim.start();
        } else {
            viewLon = tLon;
            viewLat = tLat;
            zoom = tZoom;
            shiftX = tShiftX;
            shiftY = tShiftY;
            drawnSinceJump = false;
            invalidate();
        }
        if (tell && listener != null) listener.onSelectionChanged(c);
    }

    /** Zooms so the country fills a comfortable part of the free area: in for Luxembourg, out for Russia. */
    private double targetZoom(Country c, Rect area) {
        double base = baseRadius(w(), h());
        double wantPx = Math.min(area.width(), area.height()) * 0.17;
        double r = Math.sin(Math.toRadians(Math.max(c.radiusDeg, 0.3)));
        // Zoomed out all the way (Russia, the United States), the whole globe fits in the free area too.
        double out = Math.min(1, baseRadius(area.width(), area.height()) / base);
        return Math.max(out, Math.min(7, wantPx / (base * r)));
    }

    private static double baseRadius(int w, int h) {
        return Math.min(w, h) * 0.44;
    }

    /**
     * Moves to the nearest available country in a screen direction (0 up, 1 right, 2 down, 3 left).
     * Since the selected country is centred with north up, compass bearings match screen directions.
     * The arrow opposite the last hop's undoes it: the nearest country that way is often another one.
     */
    boolean move(int dir) {
        if (selected == null) {
            selectCode("", true);
            return selected != null;
        }
        Hop last = trail.peekLast();
        if (last != null && last.dir == (dir + 2) % 4 && last.from.group != null) {
            trail.removeLast();
            select(last.from, true, true);
            return true;
        }
        double want = dir * 90.0;
        double w = wrap180(want);
        int vertical = Math.abs(w) < 1 ? 1 : Math.abs(Math.abs(w) - 180) < 1 ? -1 : 0;
        Country best = null;
        double bestScore = Double.MAX_VALUE;
        for (int pass = 0; pass < 2 && best == null; pass++) {
            double maxDev = pass == 0 ? 60 : 85;
            for (Country c : countries) {
                if (c == selected || c.group == null) continue;
                double d = distance(selected, c);
                if (d < 1e-6) continue;
                // Up/down must really go north/south: a great circle heading north from Canada
                // crosses the pole into Scandinavia, and pressing up again would bounce back. By a degree, or
                // less between neighbours closer than that (the islands of the Caribbean).
                if (vertical != 0 && ((c.lat - selected.lat) * vertical < Math.min(1, 0.4 * Math.toDegrees(d))
                        || Math.abs(wrap180(c.lon - selected.lon)) > 90)) continue;
                double dev = Math.abs(wrap180(bearing(selected, c) - want));
                if (dev > maxDev) continue;
                double score = d * (1 + Math.pow(dev / 40.0, 2));
                if (score < bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
        }
        if (best == null) return false;
        if (trail.size() == TRAIL_MAX) trail.removeFirst();
        trail.addLast(new Hop(selected, dir));
        select(best, true, true);
        return true;
    }

    private static double distance(Country a, Country b) {
        double dot = a.lx * b.lx + a.ly * b.ly + a.lz * b.lz;
        return Math.acos(Math.max(-1, Math.min(1, dot)));
    }

    /** Initial compass bearing from a to b, in degrees (0 = north, 90 = east). */
    private static double bearing(Country a, Country b) {
        double la1 = Math.toRadians(a.lat), la2 = Math.toRadians(b.lat), dl = Math.toRadians(b.lon - a.lon);
        double y = Math.sin(dl) * Math.cos(la2);
        double x = Math.cos(la1) * Math.sin(la2) - Math.sin(la1) * Math.cos(la2) * Math.cos(dl);
        return Math.toDegrees(Math.atan2(y, x));
    }

    private static double wrap180(double d) {
        d = d % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        drawnSinceJump = true;
        canvas.drawColor(0xFF05080F);
        for (int i = 0; i < stars.length; i += 3) {
            star.setAlpha((int) (255 * stars[i + 2]));
            canvas.drawCircle(stars[i] * w, stars[i + 1] * h, 1.6f, star);
        }

        float cx = w / 2f + shiftX, cy = h / 2f + shiftY;
        float R = (float) (baseRadius(w, h) * zoom);
        if (R != shaderR || cx != shaderCx || cy != shaderCy) {
            shaderMatrix.setScale(R, R);
            shaderMatrix.postTranslate(cx, cy);
            oceanShader.setLocalMatrix(shaderMatrix);
            glowShader.setLocalMatrix(shaderMatrix);
            shaderR = R;
            shaderCx = cx;
            shaderCy = cy;
        }
        canvas.drawCircle(cx, cy, R * 1.12f, glow);
        canvas.drawCircle(cx, cy, R, ocean);

        double l0 = Math.toRadians(viewLon), p0 = Math.toRadians(viewLat);
        float cl = (float) Math.cos(l0), sl = (float) Math.sin(l0), cp = (float) Math.cos(p0), sp = (float) Math.sin(p0);

        drawGraticule(canvas, cx, cy, R, cl, sl, cp, sp);

        float density = getResources().getDisplayMetrics().density;
        stroke.setStrokeWidth(Math.max(1f, 0.6f * density));
        for (Country c : countries) {
            if (c == selected) continue;
            fill.setColor(ranks.containsKey(c.code) ? EXPLORED : c.group != null ? LAND : LAND_EMPTY);
            drawCountry(canvas, c, cx, cy, R, cl, sl, cp, sp, true);
        }
        if (selected != null) {
            fill.setColor(SELECTED);
            stroke.setColor(Color.WHITE);
            stroke.setStrokeWidth(2f * density);
            drawCountry(canvas, selected, cx, cy, R, cl, sl, cp, sp, true);
            stroke.setColor(BORDER);
            // Tiny countries (Vatican, Monaco…) would be a few pixels: ring them so the selection is visible.
            float px = (float) Math.sin(Math.toRadians(selected.radiusDeg)) * R;
            if (px < 14 * density) {
                marker.setStrokeWidth(2.5f * density);
                float[] p = onScreen(selected, cx, cy, R, cl, sl, cp, sp);
                if (p[2] >= 0) canvas.drawCircle(p[0], p[1], 14 * density, marker);
            }
        }
        if (!ranking.isEmpty()) drawRanks(canvas, cx, cy, R, cl, sl, cp, sp, density);
    }

    /** Reserve space for the selection first, then the most watched visible countries. */
    private void drawRanks(Canvas canvas, float cx, float cy, float radius, float cl, float sl,
                           float cp, float sp, float density) {
        float r = 13 * density, gap = 2.3f * r;
        int used = 0;
        int selectedIndex = selected == null ? -1 : rank(selected.code) - 1;
        marker.setStrokeWidth(1.5f * density);
        for (int i = -1; i < ranking.size(); i++) {
            int index = i < 0 ? selectedIndex : i;
            if (index < 0 || (i >= 0 && index == selectedIndex)) continue;
            Country c = byCode.get(ranking.get(index).getKey());
            if (c == null) continue;
            float[] point = onScreen(c, cx, cy, radius, cl, sl, cp, sp);
            float x = point[0], y = point[1];
            if (point[2] <= 0 || x < r || x > getWidth() - r || y < r || y > getHeight() - r) continue;
            boolean crowded = false;
            for (int j = 0; j < used; j++) {
                float dx = x - labelX[j], dy = y - labelY[j];
                if (dx * dx + dy * dy < gap * gap) { crowded = true; break; }
            }
            if (crowded) continue;
            labelX[used] = x;
            labelY[used++] = y;
            fill.setColor(0xFA101927);
            canvas.drawCircle(x, y, r, fill);
            marker.setColor(c == selected ? Color.WHITE : EXPLORED);
            canvas.drawCircle(x, y, r, marker);
            rankText.setTextSize((index >= 99 ? 10 : 13) * density);
            canvas.drawText(labels[index], x, y - (rankText.ascent() + rankText.descent()) / 2, rankText);
        }
        marker.setColor(Color.WHITE);
    }

    private final float[] tmp = new float[3];

    /** Orthographic projection of a unit vector; returns (x, y, depth) with depth < 0 on the far side. */
    private float[] project(double x, double y, double z, float cl, float sl, float cp, float sp) {
        double X = y * cl - x * sl;          // cos(lat) * sin(lon - lon0)
        double C = x * cl + y * sl;          // cos(lat) * cos(lon - lon0)
        tmp[0] = (float) X;
        tmp[1] = (float) (cp * z - sp * C);
        tmp[2] = (float) (sp * z + cp * C);
        return tmp;
    }

    /** Where a country's centre is drawn: (x, y) in the view, and its depth (below 0 on the far side). */
    private float[] onScreen(Country c, float cx, float cy, float R, float cl, float sl, float cp, float sp) {
        float[] p = project(c.lx, c.ly, c.lz, cl, sl, cp, sp);
        p[0] = cx + p[0] * R;
        p[1] = cy - p[1] * R;
        return p;
    }

    /**
     * Where the chosen country is drawn right now, in the view's pixels: its centre (x, y), depth (below 0 on the far
     * side), the radius it's zoomed to fit in, then the globe's own centre (x, y) and radius. Null when none is chosen.
     */
    float[] selectedOnScreen() {
        if (selected == null || getWidth() == 0) return null;
        double l0 = Math.toRadians(viewLon), p0 = Math.toRadians(viewLat);
        float R = (float) (baseRadius(w(), h()) * zoom), cx = w() / 2f + shiftX, cy = h() / 2f + shiftY;
        float[] p = onScreen(selected, cx, cy, R, (float) Math.cos(l0), (float) Math.sin(l0), (float) Math.cos(p0), (float) Math.sin(p0));
        return new float[]{p[0], p[1], p[2], (float) (Math.sin(Math.toRadians(Math.max(selected.radiusDeg, 0.3))) * R), cx, cy, R};
    }

    private void drawCountry(Canvas canvas, Country c, float cx, float cy, float R,
                             float cl, float sl, float cp, float sp, boolean outline) {
        // Skip countries entirely on the far side.
        double labelDepth = sp * c.lz + cp * (c.lx * cl + c.ly * sl);
        if (labelDepth < -Math.sin(Math.toRadians(Math.min(c.radiusDeg, 89)))) return;
        for (int r = 0; r < c.px.length; r++) {
            float[] xs = c.px[r], ys = c.py[r], zs = c.pz[r];
            path.reset();
            boolean anyVisible = false;
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (int k = 0; k < xs.length; k++) {
                float X = ys[k] * cl - xs[k] * sl;
                float C = xs[k] * cl + ys[k] * sl;
                float Y = cp * zs[k] - sp * C;
                float depth = sp * zs[k] + cp * C;
                if (depth >= 0) {
                    anyVisible = true;
                } else {
                    // Behind the globe: pin the point to the horizon so the shape is cut off cleanly.
                    float len = (float) Math.hypot(X, Y);
                    if (len > 1e-6f) {
                        X /= len;
                        Y /= len;
                    }
                }
                float sx = cx + X * R, sy = cy - Y * R;
                if (k == 0) path.moveTo(sx, sy);
                else path.lineTo(sx, sy);
                if (sx < minX) minX = sx;
                if (sx > maxX) maxX = sx;
                if (sy < minY) minY = sy;
                if (sy > maxY) maxY = sy;
            }
            if (!anyVisible) continue;
            if (maxX < 0 || minX > getWidth() || maxY < 0 || minY > getHeight()) continue; // off screen when zoomed
            path.close();
            canvas.drawPath(path, fill);
            if (outline) canvas.drawPath(path, stroke);
        }
    }

    private void drawGraticule(Canvas canvas, float cx, float cy, float R, float cl, float sl, float cp, float sp) {
        grid.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density * 0.6f));
        for (int lon = -180; lon < 180; lon += 30) drawLine(canvas, cx, cy, R, cl, sl, cp, sp, lon, true);
        for (int lat = -60; lat <= 60; lat += 30) drawLine(canvas, cx, cy, R, cl, sl, cp, sp, lat, false);
    }

    private void drawLine(Canvas canvas, float cx, float cy, float R, float cl, float sl, float cp, float sp,
                          int fixed, boolean meridian) {
        path.reset();
        boolean pen = false;
        for (int s = -180; s <= 180; s += 4) {
            if (meridian && (s < -90 || s > 90)) continue;
            double lo = Math.toRadians(meridian ? fixed : s), la = Math.toRadians(meridian ? s : fixed);
            float[] p = project(Math.cos(la) * Math.cos(lo), Math.cos(la) * Math.sin(lo), Math.sin(la), cl, sl, cp, sp);
            if (p[2] < 0) {
                pen = false;
                continue;
            }
            float sx = cx + p[0] * R, sy = cy - p[1] * R;
            if (!pen) path.moveTo(sx, sy);
            else path.lineTo(sx, sy);
            pen = true;
        }
        canvas.drawPath(path, grid);
    }
}
