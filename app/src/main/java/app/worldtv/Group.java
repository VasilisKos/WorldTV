package app.worldtv;

import java.util.ArrayList;
import java.util.List;

/** One row in the left-hand menu: a country, a category, or a special entry. */
public class Group {
    public static final int GROUPS = 1, SEARCH = 2,
            COUNTRY = 5, CATEGORY = 6, REFRESH = 7, GLOBE = 8, SETTINGS = 9, RECENT = 10, STATS = 11, CUSTOM = 12, ADD_CUSTOM = 13, GUIDE = 14, POPULAR = 15;

    public final int type;
    public final String id;
    public final String label;
    public final int count;

    public Group(int type, String id, String label, int count) {
        this.type = type;
        this.id = id;
        this.label = label;
        this.count = count;
    }

    /** The label without the flag or icon in front of it ("🇫🇷  France" → "France"). */
    String name() {
        int i = label.indexOf("  ");
        return i >= 0 ? label.substring(i + 2) : label;
    }

    /** The flag or icon in front of the label ("🇫🇷  France" → "🇫🇷"): all the folded menu shows. */
    String icon() {
        int i = label.indexOf("  ");
        return i >= 0 ? label.substring(0, i) : label;
    }

    /** Settings with its icon: its menu entry and the title of its page. */
    static String settingsLabel() {
        return "⚙️  " + I18n.t("Settings");
    }

    /** Both guides use the same left pane. */
    static List<Group> menu(boolean radio) {
        List<Group> g = new ArrayList<>();
        g.add(new Group(Group.SEARCH, "search", "🔎  " + I18n.t("Search & browse"), 0));
        // Program guides are published for TV channels only.
        if (!radio) g.add(new Group(Group.GUIDE, "guide", "📅  " + I18n.t("Guide"), 0));
        g.add(new Group(Group.GLOBE, "globe", "🌍  " + I18n.t("Globe"), 0));
        g.add(new Group(Group.RECENT, "recent", "🕘  " + I18n.t("Recent"), 0));
        g.add(new Group(Group.GROUPS, "fav", "📁  " + I18n.t("Groups"), 0));
        g.add(new Group(Group.CUSTOM, "custom", "➕️  " + I18n.t(radio ? "My stations" : "My channels"), 0));
        // Listener counts are radio's only (owner: right above Stats).
        if (radio) g.add(new Group(Group.POPULAR, "popular", "🔥  " + I18n.t("Popular worldwide"), 0));
        g.add(new Group(Group.STATS, "stats", "📊  " + I18n.t("Stats"), 0));
        g.add(new Group(Group.SETTINGS, "settings", settingsLabel(), 0));
        g.add(new Group(Group.REFRESH, "refresh", "🔄  " + I18n.t(radio ? "Refresh stations" : "Refresh channel list"), 0));
        return g;
    }
}
