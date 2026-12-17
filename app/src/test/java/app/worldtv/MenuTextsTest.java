package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Every menu text in every language: none missing, and each keeps what the code relies on. */
public class MenuTextsTest {
    /** What String.format fills in: the next value (%d), or one by its number (%2$d). */
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d)\\$)?([a-z])");
    /** Line breaks, the double and triple spaces and the dots between them that KeyHints tells keys apart by. */
    private static final Pattern SEPARATORS = Pattern.compile("\n| {2,}(?:· {2,})?");
    /** The keys drawn as signs. */
    private static final Pattern KEY_SIGNS = Pattern.compile("[▲▼◀▶✓]");
    private static final Pattern WORD = Pattern.compile("\\p{L}+");

    private interface Check {
        /** What is wrong with a translation, or null. */
        String problem(String lang, String en, String translation);
    }

    private static List<String> problems(Check check) {
        assertTrue("the texts are loaded", I18n.T.size() > 400);
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String[]> e : new TreeMap<>(I18n.T).entrySet()) {
            for (int i = 0; i < I18n.COLUMNS.length; i++) {
                String text = e.getValue()[i];
                String problem = text == null ? null : check.problem(I18n.COLUMNS[i], e.getKey(), text);
                if (problem != null) out.add(I18n.COLUMNS[i] + ": " + e.getKey() + " → " + text + ": " + problem);
            }
        }
        return out;
    }

    private static void assertNone(Check check) {
        assertEquals("", String.join("\n", problems(check)));
    }

    private static List<String> all(Pattern p, String s) {
        List<String> out = new ArrayList<>();
        Matcher m = p.matcher(s);
        while (m.find()) out.add(m.group());
        return out;
    }

    private static String kept(Pattern p, String what, String en, String translation) {
        List<String> want = all(p, en), got = all(p, translation);
        return want.equals(got) ? null : what + " " + got + " instead of " + want;
    }

    @After
    public void english() {
        I18n.set("en");
    }

    @Test
    public void everyTextIsInEveryLanguage() {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String[]> e : new TreeMap<>(I18n.T).entrySet()) {
            for (int i = 0; i < I18n.COLUMNS.length; i++) {
                String text = e.getValue()[i];
                if (text == null || text.trim().isEmpty()) missing.add(I18n.COLUMNS[i] + ": " + e.getKey());
            }
        }
        assertEquals(Collections.emptyList(), missing);
    }

    /** What the source translates without writing it there: where it comes from (see {@link SourceTexts#unknown}). */
    private static Map<String, String[]> elsewhere() {
        List<String> genres = new ArrayList<>(), states = new ArrayList<>(), captions = new ArrayList<>();
        for (String[] genre : RadioGenres.RADIO_GENRES) genres.add(genre[1]);
        for (StreamHealth.State state : StreamHealth.State.values()) states.add(state.label);
        List<String> titles = new ArrayList<>(), descriptions = new ArrayList<>();
        for (MainActivity.CaptionChoice c : MainActivity.CaptionChoice.values()) {
            titles.add(c.title);
            descriptions.add(c.description);
            for (String label : c.labels) if (!label.endsWith("%")) captions.add(label);
        }
        Map<String, String[]> out = new TreeMap<>();
        for (String category : new String[]{"arrange: n", "arrange: cat", "arrange: e.getKey", "savedCategory: en"}) out.put(category, I18n.CATEGORIES);
        for (String genre : new String[]{"categoryLabel: g", "radioGenreItems: genre"}) out.put(genre, genres.toArray(new String[0]));
        for (String corner : new String[]{"buildSettings: StreamHealth.CORNER_NAMES", "chooseHealthCorner: name", "showHealthMenu: StreamHealth.cornerName"}) {
            out.put(corner, StreamHealth.CORNER_NAMES);
        }
        for (String label : new String[]{"buildSettings: c.labels", "showCaptionMenu: c.labels", "showCaptionMenu: label"}) out.put(label, captions.toArray(new String[0]));
        for (String title : new String[]{"buildSettings: c.title", "showCaptionMenu: c.title"}) out.put(title, titles.toArray(new String[0]));
        out.put("buildSettings: c.description", descriptions.toArray(new String[0]));
        out.put("sampleHealth: state.label", states.toArray(new String[0]));
        out.put("buildSettings: I18n.NAMES", new String[]{I18n.NAMES[0]}); // the others are each in their own language
        out.put("buildSettings: secs", new String[0]); // translated already
        return out;
    }

    /**
     * Every text the app translates is in the tables; one that isn't would be shown in English, whatever the menu
     * language is.
     */
    @Test
    public void everyTextTheAppTranslatesIsInTheTables() throws Exception {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : translatedTexts().entrySet()) {
            if (!I18n.translated(e.getKey())) missing.add(e.getKey() + " " + e.getValue());
        }
        assertEquals("texts without a translation into every language", "", String.join("\n", missing));
    }

    /** And nothing in the tables is left over from a text the app no longer has. */
    @Test
    public void everyTextInTheTablesIsUsed() throws Exception {
        Set<String> left = new TreeSet<>(I18n.T.keySet());
        left.removeAll(translatedTexts().keySet());
        assertEquals("texts nothing shows", Collections.emptySet(), left);
    }

    /** Each text the app translates, with the places it does. */
    private static Map<String, Set<String>> translatedTexts() throws Exception {
        SourceTexts source = SourceTexts.read();
        Map<String, Set<String>> out = new TreeMap<>(source.texts);
        Map<String, String[]> elsewhere = elsewhere();
        for (Map.Entry<String, Set<String>> e : source.unknown.entrySet()) {
            String[] texts = elsewhere.get(e.getKey());
            assertNotNull("add to elsewhere() which texts this can be: " + e, texts);
            for (String text : texts) out.computeIfAbsent(text, t -> new TreeSet<>()).addAll(e.getValue());
        }
        return out;
    }

    /** The tests above are worth what the source reader finds: every way a text reaches I18n, and only texts shown. */
    @Test
    public void textsAreReadFromTheSourceHoweverTheyAreTranslated() {
        SourceTexts s = new SourceTexts();
        s.read("Page", "class Page {\n"
                + "  void build(boolean on, java.util.Map<String, Integer> m) {\n"
                + "    set(I18n.t(\"Plain\")); set(I18n.f(\"%d left\", 3)); // I18n.t(\"a remark\")\n"
                + "    set(I18n.t(on ? \"Joined \" + \"text\" : mode.equals(\"key\") ? \"Second\" : \"Third\"));\n"
                + "    heading(\"Heading\");\n"
                + "    choice(\"id\", \"Title\", new String[]{\"First one\", \"50%\", I18n.f(\"Every %d\", 2)}, () -> run(\"not shown\"));\n"
                + "    notes(\"One\", \"Two (2)\");\n"
                + "    List<String> h = new ArrayList<>(); h.add(\"Hint\");\n"
                + "    set(I18n.t(h.get(0))); set(I18n.t(genre[1]));\n"
                + "  }\n"
                + "  private void choice(String id, String title, String[] labels, Runnable r) { heading(title); set(I18n.t(labels[0])); }\n"
                + "  private void heading(String label) { small(label); }\n"
                + "  private void small(String label) { if (label != null) set(I18n.upper(label)); }\n"
                + "  private void notes(String... all) { for (int i = 0; i < 2; i++) set(I18n.t(all[i])); }\n"
                + "}\n");
        assertEquals(new TreeSet<>(Arrays.asList("Plain", "%d left", "Joined text", "Second", "Third", "Heading", "Title", "First one",
                "Every %d", "One", "Two (2)", "Hint")), s.texts.keySet());
        assertEquals(Collections.singleton("Page:4"), s.texts.get("Third"));
        assertEquals(Collections.singleton("build: genre"), s.unknown.keySet());
    }

    /** Recent and groups keep a channel's categories in words, in the menu language they were saved in. */
    @Test
    public void savedCategoriesFollowTheMenuLanguage() throws Exception {
        I18n.set("es");
        Channel c = new Channel(false, "a.es", "A");
        c.tags = I18n.t("News") + Channel.BETWEEN + I18n.t("Woman");
        Channel mine = new Channel(false, "custom:1", "B"), station = new Channel(true, "r", "C");
        mine.tags = station.tags = "Noticias";
        String saved = Channel.listToJson(Arrays.asList(c, mine, station));
        assertEquals("Noticias / Mujer", Channel.listFromJson(saved).get(0).tags);
        I18n.set("de");
        List<Channel> read = Channel.listFromJson(saved);
        assertEquals("Nachrichten / Frauen", read.get(0).tags);
        assertEquals("the name given in the playlist", "Noticias", read.get(1).tags);
        assertEquals("the station's own words", "Noticias", read.get(2).tags);
        I18n.set("en");
        assertEquals("News / Woman", Channel.listFromJson(saved).get(0).tags);
        assertEquals("as older versions saved them", "News / Sports / Something else", I18n.savedCategories("Notizie, Sport, Something else"));
        assertEquals("", I18n.savedCategories(""));
    }

    /** Else a saved channel could come back in another category. */
    @Test
    public void noTwoCategoriesShareAName() {
        Map<String, String> of = new TreeMap<>();
        for (String en : I18n.CATEGORIES) {
            Set<String> names = new TreeSet<>(Arrays.asList(I18n.T.get(en)));
            names.add(en);
            for (String name : names) assertEquals(name, null, of.put(name, en));
        }
    }

    @Test
    public void liveDelayIsInTheMenuLanguage() {
        I18n.set("de");
        assertEquals("3 Std.", StreamHealth.delay(3 * 3_600_000L));
        assertEquals("5 Min.", StreamHealth.delay(5 * 60_000));
        I18n.set("zh");
        assertEquals("4.5 秒", StreamHealth.delay(4_500));
        assertEquals("366 天", StreamHealth.delay(366L * 86_400_000));
    }

    /** "2 of 4 streams": Hindi names the whole first. */
    @Test
    public void hindiCountsStreamsOutOfTheMost() {
        I18n.set("hi");
        assertEquals("4 में से 2 स्ट्रीम", I18n.f("%d of %d streams", 2, 4));
    }

    @Test
    public void everyLanguageOfferedHasItsNameAndItsTexts() {
        assertEquals(I18n.CODES.length, I18n.NAMES.length);
        List<String> offered = new ArrayList<>(Arrays.asList(I18n.CODES)), translated = new ArrayList<>(Arrays.asList(I18n.COLUMNS));
        offered.removeAll(Arrays.asList("auto", "en")); // English is what the code is written in
        Collections.sort(offered);
        Collections.sort(translated);
        assertEquals(translated, offered);

        assertEquals("Ελληνικά", I18n.NAMES[Arrays.asList(I18n.CODES).indexOf("el")]);
        I18n.set("el");
        assertEquals("el", I18n.locale().getLanguage());
        assertEquals("Ρυθμίσεις", I18n.t("Settings"));
        I18n.set("id"); // the last language before Greek was added
        assertEquals("Setelan", I18n.t("Settings"));
    }

    @Test
    public void everyTextIsFilledInWithTheSameValues() {
        assertNone((lang, en, text) -> {
            List<String> want = filledIn(en), got = filledIn(text);
            return want.equals(got) ? null : "filled in with " + got + " instead of " + want;
        });
        // A % that isn't one of them would make String.format fail.
        assertNone((lang, en, text) -> PLACEHOLDER.matcher(text).replaceAll("").contains("%") ? "a stray %" : null);
    }

    /** The values a text takes: "1d", "2s"… by their place among the arguments, whatever order the text has them in. */
    private static List<String> filledIn(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(text);
        int next = 1;
        while (m.find()) out.add((m.group(1) != null ? m.group(1) : String.valueOf(next++)) + m.group(2));
        Collections.sort(out);
        return out;
    }

    @Test
    public void lineBreaksAndSpacesBetweenKeysAreKept() {
        assertNone((lang, en, text) -> kept(SEPARATORS, "separators", en, text));
        assertNone((lang, en, text) -> text.equals(text.trim()) ? null : "spaces around it");
    }

    @Test
    public void keySignsAreKept() {
        assertNone((lang, en, text) -> kept(KEY_SIGNS, "signs", en, text));
    }

    /** Each hint has as many keys as in English, and OK is in its keycap wherever it is in the English one. */
    @Test
    public void keyHintsHaveTheSameKeys() {
        assertNone((lang, en, text) -> {
            if (!en.contains("  ")) return null;
            List<String[]> want = KeyHints.parse(en), got = KeyHints.parse(text);
            if (want.size() != got.size()) return got.size() + " parts instead of " + want.size();
            for (int i = 0; i < want.size(); i++) {
                String wantKey = want.get(i)[0], key = got.get(i)[0];
                if ((wantKey == null) != (key == null)) return "part " + i + " has the key " + key + " instead of " + wantKey;
                if (wantKey != null && all(WORD, wantKey).contains("OK") != all(WORD, key).contains("OK")) return "the key " + key;
            }
            return null;
        });
    }

    /** OK is what the remote says: in Latin letters everywhere, not the Greek or Russian ones that look the same. */
    @Test
    public void okIsInLatinLetters() {
        assertNone((lang, en, text) -> {
            for (String word : all(WORD, text)) if (word.matches("[OΟО][KΚК]") && !word.equals("OK")) return "OK in other letters";
            return all(Pattern.compile("\\bOK\\b"), en).size() <= all(Pattern.compile("OK"), text).size() ? null : "OK is missing";
        });
    }

    /** A letter of another alphabet that looks the same breaks searching, spoken menus and the font. */
    @Test
    public void noWordMixesAlphabets() {
        assertNone((lang, en, text) -> {
            for (String word : all(WORD, text)) {
                boolean latin = false, greek = false;
                for (int i = 0; i < word.length(); i++) {
                    Character.UnicodeScript script = Character.UnicodeScript.of(word.charAt(i));
                    latin |= script == Character.UnicodeScript.LATIN;
                    greek |= script == Character.UnicodeScript.GREEK;
                    if (script == Character.UnicodeScript.CYRILLIC) return "Cyrillic letters in " + word;
                }
                if (greek && !lang.equals("el")) return "Greek letters in " + word;
                if (greek && latin) return "Greek and Latin letters in " + word;
            }
            return null;
        });
    }

    /** Greek asks with ; and quotes with «». */
    @Test
    public void greekHasItsOwnPunctuation() {
        assertNone((lang, en, text) -> {
            if (!lang.equals("el")) return null;
            if (text.contains("?")) return "a Latin question mark";
            if (en.endsWith("?") != text.endsWith(";")) return en.endsWith("?") ? "not a question" : "a question";
            return all(Pattern.compile("[“”„\"]"), text).isEmpty() ? null : "other quotes";
        });
    }

    /** The viewer is spoken to as a friend, not formally: no -στε / -ετε / -άτε verbs, no σας. */
    @Test
    public void greekSpeaksInformally() {
        Pattern formal = Pattern.compile("(?<!\\p{L})(?:\\p{L}+(?:στε|ξτε|ψτε|ετε|είτε|άτε)|σας|εσάς)(?!\\p{L})");
        assertTrue(formal.matcher("Δοκιμάστε ξανά").find());
        assertNone((lang, en, text) -> lang.equals("el") && formal.matcher(text).find() ? "formal" : null);
    }

    @Test
    public void greekKeysAreNamedInTheirKeycaps() {
        I18n.set("el");
        assertEquals("[OK ή ΠΙΣΩ]κλείσιμο", keys("OK or BACK  close"));
        assertEquals("[OK]επιλογή [◀ ή ΠΙΣΩ]επιστροφή", keys("OK  choose  ·  ◀ or BACK  go back"));
        assertEquals("[OK]άνοιγμα [ΠΙΣΩ]κλείσιμο", keys("OK  open   ·   BACK  close"));
        assertEquals("[Κράτα OK]επιλογές", keys("Hold OK  options"));
        assertEquals("[▲ στην κορυφή]μετάβαση στα φίλτρα", keys("▲ at the top  ·  go to the filters"));
        assertEquals("[▶ / ξανά OK]προβολή σε πλήρη οθόνη", keys("▶ / OK again  ·  watch full screen"));
        // The key BACK is always ΠΙΣΩ.
        assertNone((lang, en, text) -> lang.equals("el") && en.contains("BACK") != text.contains("ΠΙΣΩ") ? "the key BACK" : null);
    }

    private static String keys(String en) {
        List<String> out = new ArrayList<>();
        for (String[] item : KeyHints.parse(I18n.t(en))) out.add((item[0] == null ? "" : "[" + item[0] + "]") + item[1]);
        return String.join(" ", out);
    }

    /** Greek capitals have no accents, except Ή ("or"); a diaeresis stays. Other languages keep theirs. */
    @Test
    public void headingsAreInProperCapitals() {
        I18n.set("el");
        assertEquals("ΣΥΝΗΘΕΙΕΣ", I18n.upper("Habits"));
        assertEquals("ΧΩΡΕΣ ΠΟΥ ΕΧΕΙΣ ΕΞΕΡΕΥΝΗΣΕΙ", I18n.upper("Countries you've tuned in to"));
        assertEquals("ΔΙΑΓΡΑΦΗ", I18n.upper("Delete"));
        assertEquals("OK Ή ΠΙΣΩ  ΚΛΕΙΣΙΜΟ", I18n.upper("OK or BACK  close"));
        assertEquals("ΠΡΟΣΦΑΤΑ", I18n.upper("Recent"));
        assertEquals("a text without a translation, with ΐ and ϊ", "ΤΑΪΛΑΝΔΗ ΠΡΩΪΜΟ", I18n.upper("Ταϊλάνδη πρωΐμο"));
        I18n.set("es");
        assertEquals("HÁBITOS", I18n.upper("Habits"));
    }

    @Test
    public void greekNamesAreFoundSortedAndJumpedToWithoutAccents() {
        // Σ at the end of a word is written ς: either finds the other, in the middle of a word too.
        assertEquals(Channel.norm("ΕΛΛΑΣ"), Channel.norm("Ελλάς"));
        assertTrue(Channel.norm("Κόσμος").contains(Channel.norm("ΚΟΣ")));
        assertEquals("ειδησεισ", Channel.norm("Ειδήσεις"));
        I18n.set("el");
        assertTrue(I18n.countryMatches("GR", I18n.country("GR", "Greece"), Channel.norm("ΕΛΛΑΔΑ")));
        assertTrue("the English name still works", I18n.countryMatches("GR", I18n.country("GR", "Greece"), Channel.norm("greece")));
        assertEquals('Ε', LetterJump.letter("Έψιλον"));
        assertEquals('Ω', LetterJump.letter("ώρα"));
        List<Channel> list = new ArrayList<>();
        for (String n : new String[]{"Ωμέγα", "Έψιλον", "Άλφα", "Ζήτα", "άνεμος", "Εκκλησία"}) list.add(new Channel(false, n, n));
        I18n.sortByName(list);
        List<String> names = new ArrayList<>();
        for (Channel c : list) names.add(c.name);
        assertEquals(Arrays.asList("Άλφα", "άνεμος", "Εκκλησία", "Έψιλον", "Ζήτα", "Ωμέγα"), names);
    }
}
