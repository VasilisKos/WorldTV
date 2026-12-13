package app.worldtv;

import java.util.List;

/** A list bookmark that survives sorting, filtering and radio results arriving later. */
final class ListCursor {
    private final String key;
    private final int type, position;

    ListCursor(List<Group> folders, List<Channel> channels, int row) {
        position = row;
        int index = row - folders.size();
        if (row >= 0 && index < 0) {
            Group folder = folders.get(row);
            type = folder.type;
            key = folder.id;
        } else {
            type = -1;
            key = index >= 0 && index < channels.size() ? channels.get(index).key() : null;
        }
    }

    int resolve(List<Group> folders, List<Channel> channels) {
        if (key != null) {
            if (type == -1) {
                int index = position - folders.size();
                if (index >= 0 && index < channels.size() && key.equals(channels.get(index).key())) return position;
                for (int i = 0; i < channels.size(); i++) {
                    if (key.equals(channels.get(i).key())) return i + folders.size();
                }
            } else {
                for (int i = 0; i < folders.size(); i++) {
                    Group g = folders.get(i);
                    if (g.type == type && key.equals(g.id)) return i;
                }
            }
        }
        return Math.min(Math.max(0, position), folders.size() + channels.size() - 1);
    }
}
