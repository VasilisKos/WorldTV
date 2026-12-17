package app.worldtv;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The texts the app translates, read from its source: what is written where I18n.t, f or upper gets it, also by way
 * of a method that hands its own parameter on to them (header, choice, notes…). Those methods are found by
 * themselves, so a new one is followed too. What can't be followed is in {@link #unknown}.
 */
final class SourceTexts {
    /** Each text, with the places it is translated ("MainActivity:1083"). */
    final Map<String, Set<String>> texts = new TreeMap<>();
    /** What is translated but isn't written there: its method and itself up to its first bracket ("genres: genre" for genre[1]), with the places. */
    final Map<String, Set<String>> unknown = new TreeMap<>();

    /** Comments, text blocks, strings and characters. */
    private static final Pattern PART = Pattern.compile(
            "//[^\\n]*|/\\*.*?\\*/|\"\"\".*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])+'", Pattern.DOTALL);
    /** A string in {@link Source#code}: its number in {@link Source#strings}. */
    private static final Pattern STRING = Pattern.compile("«(\\d+)»");
    private static final Pattern JOINED = Pattern.compile("«(\\d+)»\\s*\\+\\s*«(\\d+)»");
    private static final Pattern DECLARED = Pattern.compile(
            "[\\w>\\]]\\s+(\\w+)\\s*\\(([^(){};]*(?:\\([^()]*\\)[^(){};]*)*)\\)\\s*(?:throws [\\w., ]+)?\\{");
    private static final Pattern NAME = Pattern.compile("\\w+");
    /** A list that is filled first: h.get(i) is whatever h.add(…) was given. */
    private static final Pattern FROM_LIST = Pattern.compile("(\\w+)\\.get\\(.*", Pattern.DOTALL);

    private static final class Method {
        String name;
        List<String> params;
        boolean varargs;
        int from, to; // its body
        /** The parameters that are translated, by place. */
        final Set<Integer> translated = new TreeSet<>();
    }

    private static final class Source {
        String file, code;
        final List<String> strings = new ArrayList<>();
        final List<Method> methods = new ArrayList<>();
    }

    static SourceTexts read() throws IOException {
        File[] files = new File("src/main/java/app/worldtv").listFiles((d, n) -> n.endsWith(".java"));
        assertNotNull(files);
        assertTrue(files.length > 10);
        SourceTexts out = new SourceTexts();
        for (File f : files) out.read(f.getName().replace(".java", ""), Fakes.read(f));
        return out;
    }

    void read(String file, String java) {
        Source s = new Source();
        s.file = file;
        s.code = withoutStrings(java, s.strings);
        methods(s);
        // I18n calls its own methods without its name.
        Matcher call = Pattern.compile((file.equals("I18n") ? "(?<![\\w.])" : "\\bI18n\\.") + "(?:t|f|upper)\\(").matcher(s.code);
        while (call.find()) {
            if (declared(s, call.start())) continue;
            translated(s, call.start(), arguments(s.code, call.end() - 1).get(0));
        }
        // What is given to a method that translates it, until no more such methods turn up.
        Set<String> followed = new TreeSet<>();
        for (boolean more = true; more; ) {
            more = false;
            for (Method m : new ArrayList<>(s.methods)) {
                for (int param : new ArrayList<>(m.translated)) {
                    if (!followed.add(m.from + " " + param)) continue;
                    more = true;
                    given(s, m, param);
                }
            }
        }
    }

    private void given(Source s, Method m, int param) {
        Matcher call = Pattern.compile("(?<![\\w.])" + m.name + "\\(").matcher(s.code);
        while (call.find()) {
            if (declared(s, call.start())) continue;
            List<String> args = arguments(s.code, call.end() - 1);
            boolean many = m.varargs && param == m.params.size() - 1;
            if (many ? args.size() <= param : args.size() != m.params.size()) continue; // another of the same name
            for (int i = param; i < (many ? args.size() : param + 1); i++) translated(s, call.start(), args.get(i));
        }
    }

    /** Notes the texts a translated expression can be. */
    private void translated(Source s, int at, String expression) {
        String e = expression.trim();
        while (e.startsWith("(") && closing(e, 0) == e.length() - 1) e = e.substring(1, e.length() - 1).trim();
        String place = s.file + ":" + (1 + s.code.substring(0, at).chars().filter(c -> c == '\n').count());

        int then = top(e, 0, '?');
        if (then >= 0) { // the condition isn't shown
            int otherwise = otherwise(e, then + 1);
            translated(s, at, e.substring(then + 1, otherwise));
            translated(s, at, e.substring(otherwise + 1));
            return;
        }
        if (e.startsWith("new String[]") && e.endsWith("}")) {
            for (String item : split(e.substring(e.indexOf('{') + 1, e.length() - 1))) translated(s, at, item);
            return;
        }
        Matcher string = STRING.matcher(e);
        if (string.matches()) {
            String text = s.strings.get(Integer.parseInt(string.group(1)));
            if (text.codePoints().anyMatch(Character::isLetter)) note(texts, text, place); // "50%" is the same in every language
            return;
        }
        if (e.isEmpty() || e.equals("null") || e.contains("->") || e.matches("(?s)I18n\\.\\w+\\(.*")) return; // nothing, or translated already
        String name = e.split("[(\\[]")[0];
        List<Method> around = new ArrayList<>();
        for (Method m : s.methods) if (m.from <= at && at < m.to) around.add(m);
        for (Method m : around) {
            int param = m.params.indexOf(name);
            if (param < 0) continue;
            m.translated.add(param);
            return;
        }
        Method in = around.isEmpty() ? null : around.get(around.size() - 1);
        Matcher list = FROM_LIST.matcher(e);
        if (list.matches() && in != null) {
            Matcher add = Pattern.compile("\\b" + list.group(1) + "\\.add\\(").matcher(s.code);
            boolean found = false;
            for (int from = in.from; add.find(from) && add.start() < in.to; from = add.end()) {
                translated(s, add.start(), arguments(s.code, add.end() - 1).get(0));
                found = true;
            }
            if (found) return;
        }
        note(unknown, (in == null ? "" : in.name + ": ") + (name.contains("«") ? shown(s, e) : name), place);
    }

    private static void note(Map<String, Set<String>> map, String text, String place) {
        map.computeIfAbsent(text, t -> new TreeSet<>()).add(place);
    }

    /** With its strings back in, for a message. */
    private static String shown(Source s, String code) {
        Matcher m = STRING.matcher(code);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement('"' + s.strings.get(Integer.parseInt(m.group(1))) + '"'));
        return m.appendTail(b).toString();
    }

    /** The code without comments, its strings replaced by their numbers; those joined with + are one. */
    private static String withoutStrings(String java, List<String> strings) {
        Matcher part = PART.matcher(java);
        StringBuffer b = new StringBuffer();
        while (part.find()) {
            String p = part.group(), with = p.startsWith("\"") ? "«" + strings.size() + "»" : p.startsWith("'") ? "0" : "";
            if (p.startsWith("\"\"\"")) strings.add(p); // only the website's page
            else if (p.startsWith("\"")) strings.add(unescape(p.substring(1, p.length() - 1)));
            // The lines stay countable.
            part.appendReplacement(b, Matcher.quoteReplacement(with + p.replaceAll("[^\\n]", "")));
        }
        String code = part.appendTail(b).toString();
        for (Matcher m = JOINED.matcher(code); m.find(); m = JOINED.matcher(code)) {
            strings.add(strings.get(Integer.parseInt(m.group(1))) + strings.get(Integer.parseInt(m.group(2))));
            code = code.substring(0, m.start()) + "«" + (strings.size() - 1) + "»" + m.group().replaceAll("[^\\n]", "") + code.substring(m.end());
        }
        return code;
    }

    /** A Java string literal's text, as the program sees it. */
    private static String unescape(String literal) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < literal.length(); i++) {
            char c = literal.charAt(i);
            if (c != '\\') {
                b.append(c);
                continue;
            }
            char e = literal.charAt(++i);
            if (e == 'n') b.append('\n');
            else if (e == 't') b.append('\t');
            else if (e == 'u') {
                b.append((char) Integer.parseInt(literal.substring(i + 1, i + 5), 16));
                i += 4;
            } else b.append(e);
        }
        return b.toString();
    }

    private static void methods(Source s) {
        Matcher m = DECLARED.matcher(s.code);
        for (int from = 0; m.find(from); from = m.end()) {
            if (Arrays.asList("if", "for", "while", "switch", "catch", "synchronized", "try").contains(m.group(1))
                    || s.code.substring(Math.max(0, m.start(1) - 5), m.start(1)).matches("(?s).*\\bnew\\s+")) continue;
            Method method = new Method();
            method.name = m.group(1);
            method.varargs = m.group(2).contains("...");
            method.params = new ArrayList<>();
            for (String param : split(m.group(2))) {
                String last = "";
                for (Matcher name = NAME.matcher(param); name.find(); ) last = name.group();
                if (!last.isEmpty()) method.params.add(last);
            }
            method.from = m.end() - 1;
            method.to = closing(s.code, method.from);
            s.methods.add(method);
        }
    }

    /** Whether a method is declared here rather than called: its body follows. */
    private static boolean declared(Source s, int at) {
        int end = closing(s.code, s.code.indexOf('(', at));
        return s.code.substring(end + 1).matches("(?s)\\s*(?:throws [\\w., ]+)?\\{.*");
    }

    /** The place of the bracket that closes the one at {@code open}. */
    private static int closing(String code, int open) {
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '(' || c == '[' || c == '{') depth++;
            else if ((c == ')' || c == ']' || c == '}') && --depth == 0) return i;
        }
        throw new AssertionError("no closing bracket: " + code.substring(open, Math.min(code.length(), open + 80)));
    }

    private static List<String> arguments(String code, int open) {
        return split(code.substring(open + 1, closing(code, open)));
    }

    /** At the commas outside every bracket (those of a type, Map&lt;A, B&gt;, count as brackets). */
    private static List<String> split(String list) {
        List<String> out = new ArrayList<>();
        Matcher generic = Pattern.compile("<[\\w\\s,.?\\[\\]]*>").matcher(list);
        StringBuffer plain = new StringBuffer();
        while (generic.find()) generic.appendReplacement(plain, generic.group().replaceAll(".", "_"));
        String at = generic.appendTail(plain).toString();
        int from = 0;
        for (int comma; (comma = top(at, from, ',')) >= 0; from = comma + 1) out.add(list.substring(from, comma));
        out.add(list.substring(from));
        return out;
    }

    /** The first {@code c} from {@code from} on, outside every bracket, or -1. */
    private static int top(String code, int from, char c) {
        for (int i = from; i < code.length(); i++) {
            char at = code.charAt(i);
            if (at == c) return i;
            if (at == '(' || at == '[' || at == '{') i = closing(code, i);
        }
        return -1;
    }

    /** The : that belongs to the ? before {@code from}. */
    private static int otherwise(String code, int from) {
        int open = 1;
        for (int i = from; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '(' || c == '[' || c == '{') i = closing(code, i);
            else if (c == '?') open++;
            else if (c == ':' && --open == 0) return i;
        }
        throw new AssertionError("no other choice: " + code);
    }
}
