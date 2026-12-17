package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Every section, heading and row of Settings in order, written down while the app builds its own screen from
 * them. The companion website is drawn from this, so the two always match. Used on the UI thread only.
 */
final class SettingsModel {
    static final class Row {
        final String id, title;
        final Supplier<String> desc;
        private final boolean heading;
        private Supplier<List<String[]>> options; // {value, label}
        private Supplier<String> get, value;
        private Consumer<String> set;
        private Runnable run;
        private Supplier<Boolean> available = () -> true;
        private Supplier<Boolean> onTv = () -> false;
        private boolean confirm, appOnly;
        private Supplier<String[]> notes; // title, text, title, text…: read as they are now

        private Row(String id, String title, Supplier<String> desc, boolean heading) {
            this.id = id;
            this.title = title;
            this.desc = desc;
            this.heading = heading;
        }

        /** A list to choose from. */
        Row choices(Supplier<List<String[]>> options, Supplier<String> get, Consumer<String> set) {
            this.options = options;
            this.get = get;
            this.set = set;
            return this;
        }

        /** Asks first, and can't be pressed while there is nothing to clear. */
        Row clears(Supplier<Boolean> available, Runnable clear) {
            this.available = available;
            run = clear;
            confirm = true;
            return this;
        }

        /** Carries on on the TV's screen, when this says so. */
        Row onTv(Supplier<Boolean> when) {
            onTv = when;
            return this;
        }

        /** Of no use on the website itself. */
        void appOnly() {
            appOnly = true;
        }

        private JSONObject json() throws JSONException {
            if (notes != null) {
                JSONArray a = new JSONArray();
                String[] n = notes.get();
                for (int i = 0; i + 1 < n.length; i += 2) a.put(new JSONArray().put(n[i]).put(n[i + 1]));
                return new JSONObject().put("type", "notes").put("notes", a);
            }
            JSONObject o = new JSONObject().put("title", title);
            if (heading) return o.put("type", "heading");
            o.put("id", id).put("desc", desc.get());
            if (value != null) o.put("value", clean(value.get()));
            if (options == null) {
                return o.put("type", "action").put("confirm", confirm).put("onTv", onTv.get()).put("available", available.get());
            }
            JSONArray a = new JSONArray();
            for (String[] i : options.get()) a.put(new JSONArray().put(i[0]).put(i[1]));
            return o.put("type", "choice").put("options", a).put("now", get.get());
        }

        /** Without the arrows that say a row opens something on the TV. */
        private static String clean(String s) {
            return s.replace("‹", "").replace("›", "").trim();
        }
    }

    private static final class Section {
        final String icon, title;
        final List<Row> rows = new ArrayList<>();

        Section(String icon, String title) {
            this.icon = icon;
            this.title = title;
        }
    }

    private final List<Section> sections = new ArrayList<>();

    void section(String icon, String title) {
        sections.add(new Section(icon, title));
    }

    void heading(String title) {
        add(new Row("", title, () -> "", true));
    }

    /** Something to read: titles with their text, as they are whenever asked (some can change: This TV's address). */
    void notes(Supplier<String[]> notes) {
        add(new Row("", "", () -> "", true)).notes = notes;
    }

    Row row(String id, String title, Supplier<String> desc) {
        return add(new Row(id, title, desc, false));
    }

    Row action(String id, String title, Supplier<String> desc, Supplier<String> value, Runnable run) {
        Row r = row(id, title, desc);
        r.value = value;
        r.run = run;
        return r;
    }

    private Row add(Row r) {
        sections.get(sections.size() - 1).rows.add(r);
        return r;
    }

    private Row find(String id) {
        for (Section s : sections) for (Row r : s.rows) if (!r.heading && r.id.equals(id)) return r;
        return null;
    }

    JSONArray json() throws JSONException {
        JSONArray out = new JSONArray();
        for (Section s : sections) {
            JSONArray rows = new JSONArray();
            for (Row r : s.rows) if (!r.appOnly) rows.put(r.json());
            out.put(new JSONObject().put("icon", s.icon).put("title", s.title).put("rows", rows));
        }
        return out;
    }

    /** @return false for a setting or value that isn't offered */
    boolean set(String id, String value) {
        Row r = find(id);
        if (r == null || r.options == null) return false;
        for (String[] o : r.options.get()) {
            if (!o[0].equals(value)) continue;
            if (!value.equals(r.get.get())) r.set.accept(value);
            return true;
        }
        return false;
    }

    boolean run(String id) {
        Row r = find(id);
        if (r == null || r.run == null || r.appOnly || r.options != null || !r.available.get()) return false;
        r.run.run();
        return true;
    }
}
