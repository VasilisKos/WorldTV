package app.worldtv;

/** One row in the left-hand menu: a country, a category, or a special entry. */
public class Group {
    public static final int HEADER = 0, GROUPS = 1, SEARCH = 2, POPULAR = 4,
            COUNTRY = 5, CATEGORY = 6, REFRESH = 7, GLOBE = 8, SETTINGS = 9, RECENT = 10, STATS = 11, CUSTOM = 12, ADD_CUSTOM = 13;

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

    static Group header(String label) {
        return new Group(HEADER, "h:" + label, label, 0);
    }
}
