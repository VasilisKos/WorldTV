package app.worldtv;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Map;

/**
 * Lists kept on disk in a compact binary layout, read in a fraction of the time their downloads take: the merged
 * TV catalog, the radio lists and the program guides. A file starts with its format and a header saying what it was made from, and
 * ends with the format again, so one that was cut short or made from other downloads is never used.
 */
final class DataFile {
    private DataFile() {}

    interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    interface Parser<T> {
        T read(DataInputStream in) throws IOException;
    }

    static void write(File file, int format, String header, Body body) throws IOException {
        Util.writeAtomically(file, raw -> {
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(raw, 65536));
            out.writeInt(format);
            out.writeUTF(header);
            body.write(out);
            out.writeInt(format); // complete
            out.flush();
        });
    }

    /** @throws IOException when there is none, it is damaged, or it has another format or header */
    static <T> T read(File file, int format, String header, Parser<T> parser) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 65536))) {
            if (in.readInt() != format || !in.readUTF().equals(header)) throw new IOException("Outdated");
            T t = parser.read(in);
            if (in.readInt() != format) throw new IOException("Damaged");
            return t;
        } catch (RuntimeException e) {
            throw new IOException("Damaged", e);
        }
    }

    static void put(DataOutputStream out, String s) throws IOException {
        out.writeBoolean(s != null);
        if (s != null) out.writeUTF(s);
    }

    static void put(DataOutputStream out, String[] list) throws IOException {
        out.writeShort(list.length);
        for (String s : list) put(out, s);
    }

    /** @param same texts already read, to keep one copy of values that repeat; null for ones that don't */
    static String get(DataInputStream in, Map<String, String> same) throws IOException {
        if (!in.readBoolean()) return null;
        String s = in.readUTF();
        return same == null ? s : same(same, s);
    }

    /**
     * The copy of a text already met, so that values that repeat (countries, tags, the same show all day) are
     * kept once; the text itself when it is new, or null.
     *
     * @param same the texts met so far
     */
    static String same(Map<String, String> same, String s) {
        if (s == null) return null;
        String first = same.putIfAbsent(s, s);
        return first != null ? first : s;
    }

    static String[] getAll(DataInputStream in, Map<String, String> same) throws IOException {
        String[] list = new String[in.readShort()];
        for (int i = 0; i < list.length; i++) list[i] = get(in, same);
        return list;
    }

    /** A channel or station with its streams; what is worked out from these (tags, search name) is not kept. */
    static void putChannel(DataOutputStream out, Channel ch) throws IOException {
        put(out, ch.id);
        put(out, ch.name);
        put(out, ch.country);
        put(out, ch.countryName);
        put(out, ch.logo);
        put(out, ch.categories);
        put(out, ch.languages);
        out.writeShort(ch.sources.size());
        for (Channel.Source src : ch.sources) {
            put(out, src.url);
            put(out, src.referrer);
            put(out, src.userAgent);
            put(out, src.quality);
            put(out, src.label);
            out.writeBoolean(src.geoBlocked);
            put(out, src.feed);
        }
    }

    static Channel getChannel(DataInputStream in, boolean radio, Map<String, String> same) throws IOException {
        Channel ch = new Channel(radio, get(in, null), get(in, null));
        ch.country = get(in, same);
        ch.countryName = get(in, same);
        ch.logo = get(in, null);
        ch.categories = getAll(in, same);
        ch.languages = getAll(in, same);
        for (int i = in.readShort(); i > 0; i--) {
            ch.sources.add(new Channel.Source(get(in, null), get(in, same), get(in, same), get(in, same),
                    get(in, same), in.readBoolean(), get(in, same)));
        }
        return ch;
    }
}
