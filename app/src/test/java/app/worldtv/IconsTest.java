package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import androidx.core.graphics.PathParser;

import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The one-colour icons drawn in place of the emojis in labels, on the TV and on the website. How they look drawn is
 * checked on a device (IconLookTest).
 */
public class IconsTest {
    /** The picture characters that stay as they are: already one colour in every font. */
    private static final String PLAIN = "✓✕♪";

    /** How many numbers each path command takes. */
    private static final Map<Character, Integer> NUMBERS = Map.of('m', 2, 'l', 2, 'h', 1, 'v', 1, 'c', 6, 's', 4, 'a', 7, 'z', 0);

    /** Every path is whole (each command with all its numbers) and each of its lines and curves ends inside its 24×24 box. */
    @Test
    public void everyIconIsAWholePathInsideItsBox() {
        for (String[] icon : Icons.TABLE) {
            PathParser.PathDataNode[] nodes = PathParser.createNodesFromPathData(icon[1]);
            assertTrue(icon[0] + " has a shape", nodes != null && nodes.length > 3);
            float x = 0, y = 0, startX = 0, startY = 0;
            for (PathParser.PathDataNode node : nodes) {
                char type = node.mType, command = Character.toLowerCase(type);
                float[] n = node.mParams;
                Integer takes = NUMBERS.get(command);
                assertNotNull(icon[0] + ", an unknown command: " + type, takes);
                assertTrue(icon[0] + ", " + type + " with " + n.length + " numbers", takes == 0 ? n.length == 0 : n.length > 0 && n.length % takes == 0);
                boolean relative = type == command;
                if (command == 'z') {
                    x = startX;
                    y = startY;
                }
                for (int i = 0; takes > 0 && i < n.length; i += takes) {
                    float endX = n[i + takes - (takes == 1 ? 1 : 2)], endY = n[i + takes - 1];
                    if (command != 'v') x = relative ? x + endX : endX;
                    if (command != 'h') y = relative ? y + endY : endY;
                    if (command == 'm' && i == 0) {
                        startX = x;
                        startY = y;
                    }
                    assertTrue(icon[0] + " leaves its box at " + x + "," + y, x > -0.01f && x < 24.01f && y > -0.01f && y < 24.01f);
                }
            }
        }
    }

    /**
     * No label is left with a colour emoji: each one written in the app's own texts has an icon. (Read from the
     * source, so that an emoji used in a new label is caught too.)
     */
    @Test
    public void everyEmojiInTheAppsTextsHasAnIcon() throws Exception {
        Set<String> found = new TreeSet<>();
        // Texts ("…" and text blocks), besides the comments and characters that could be taken for one.
        Pattern part = Pattern.compile("//[^\\n]*|/\\*.*?\\*/|\"\"\".*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])+'", Pattern.DOTALL);
        File[] files = new File("src/main/java/app/worldtv").listFiles((d, n) -> n.endsWith(".java"));
        assertNotNull(files);
        for (File f : files) {
            Matcher m = part.matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            while (m.find()) {
                String text = m.group();
                if (text.charAt(0) != '"') continue;
                for (int at = 0; at < text.length(); at += Character.charCount(text.codePointAt(at))) {
                    if (!isPicture(text.codePointAt(at))) continue;
                    String emoji = new String(Character.toChars(text.codePointAt(at)));
                    assertTrue("no icon for " + emoji + " in " + f.getName(), Icons.find(text, at) >= 0);
                    if (!f.getName().equals("Icons.java")) found.add(emoji);
                }
            }
        }
        // Where each kind of label is made; without them the source wasn't read as meant.
        for (String used : new String[]{"🔍", "📺", "📻", "🔒", "🎲", "🌐", "🩺", "☑"}) assertTrue(used + " in " + found, found.contains(used));
        // And no icon is kept that nothing shows.
        for (String[] icon : Icons.TABLE) assertTrue("nothing shows " + icon[0], found.contains(icon[0]));
    }

    /** A character a TV's font may draw as a colour picture: symbols and emojis, not letters, arrows, key triangles or flags. */
    private static boolean isPicture(int code) {
        if (PLAIN.indexOf(code) >= 0 || code >= 0x1F1E6 && code <= 0x1F1FF) return false;
        return code >= 0x1F000 && code < 0x20000 || code >= 0x2600 && code <= 0x27BF || code >= 0x2B00 && code <= 0x2BFF
                || code >= 0x2300 && code <= 0x23FF || code == 'ℹ';
    }

    /** The icon found is the emoji's own (found by halving the table, which must be in order). */
    @Test
    public void eachEmojiFindsItsOwnIconAndItsEnd() {
        for (int i = 0; i < Icons.TABLE.length; i++) {
            String emoji = Icons.TABLE[i][0], label = "ab" + emoji + "  Name";
            assertEquals(emoji, i, Icons.find(label, 2));
            assertEquals(emoji + " ends", 2 + emoji.length(), Icons.end(label, 2));
        }
        assertEquals("the colour mark after it goes with it", 2, Icons.end("⚙\uFE0F  Settings", 0));
        assertEquals("at the end of a text", 2, Icons.end("📺", 0));
    }

    /** Flags, one-colour marks and letters aren't icons, and such a text is shown as the very object it was. */
    @Test
    public void flagsAndPlainTextStayAsTheyAre() {
        for (String text : new String[]{"🇫🇷  France", "🇺🇸", "✓ ✕ ♪ ＋ • ● ■ ▾ › “é” · …", "Новости", "ニュース 新闻 뉴스", ""}) {
            for (int at = 0; at < text.length(); at++) assertEquals(text + " at " + at, -1, Icons.find(text, at));
            assertSame(text, ArrowText.decorate(text));
        }
    }

    /** The website gets the TV's own pictures: for its menu, its sections (the app's Settings) and what it says about channels. */
    @Test
    public void theWebsiteHasTheSameIcons() throws Exception {
        Matcher table = Pattern.compile("const ICONS=(\\{.*?\\})[,;]").matcher(CompanionPage.HTML);
        assertTrue("the page holds its icons", table.find());
        JSONObject icons = new JSONObject(table.group(1));
        for (Iterator<String> keys = icons.keys(); keys.hasNext(); ) {
            String emoji = keys.next();
            assertEquals(emoji, Icons.TABLE[Icons.find(emoji, 0)][1], icons.getString(emoji));
        }
        StringBuilder shown = new StringBuilder(Channel.lockedText()).append("📁"); // Groups & Recent: a group's name
        for (String[] section : MainActivity.SETTINGS_ICONS) shown.append(section[1]);
        shown.append(CompanionPage.HTML);
        for (int at = 0; at < shown.length(); at += Character.charCount(Character.codePointAt(shown, at))) {
            int icon = Icons.find(shown, at);
            if (icon >= 0) assertTrue("the page has no icon for " + Icons.TABLE[icon][0], icons.has(Icons.TABLE[icon][0]));
        }
    }

    /** Settings' sections and the options' rows each have one, so their names line up (all icons are as wide). */
    @Test
    public void everySettingsAndOptionsRowHasAnIcon() {
        for (String[][] table : new String[][][]{MainActivity.SETTINGS_ICONS, MainActivity.OPTION_ICONS}) {
            for (String[] row : table) {
                assertTrue(row[0], Icons.find(row[1], 0) >= 0);
                assertEquals(row[0] + ": the icon alone", row[1].length(), Icons.end(row[1], 0));
            }
        }
    }
}
