package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The website's header shows the TV's whole model and address line ("Google AOSP TV on x86 · 192.168.1.20"):
 * no style that reaches that line, on its own element or inherited from the header around it, keeps it on one
 * line or cuts it off, at any width (the phone layout's @media rules included).
 */
public class CompanionHeaderTest {
    /** One element of the page: its tag, id and classes. */
    private record Element(String tag, String id, List<String> classes) {
        boolean matches(String compound) {
            Matcher part = Pattern.compile("([#.]?)([A-Za-z0-9_-]+|\\*)").matcher(compound);
            boolean any = false;
            while (part.find()) {
                any = true;
                String kind = part.group(1), name = part.group(2);
                boolean ok = kind.equals("#") ? name.equals(id)
                        : kind.equals(".") ? classes.contains(name)
                        : name.equals("*") || name.equals(tag);
                if (!ok) return false;
            }
            return any;
        }
    }

    /** The element with this id and the elements around it, outermost first, read from the page itself. */
    private static List<Element> pathTo(String id) {
        String html = CompanionPage.HTML;
        int at = html.indexOf("id='" + id + "'");
        assertTrue(id + " is on the page", at > 0);
        List<Element> open = new ArrayList<>();
        Matcher tag = Pattern.compile("<(/?)([a-z0-9]+)([^>]*)>").matcher(html.substring(html.indexOf("<body"), at + 1));
        while (tag.find()) {
            String name = tag.group(2), attrs = tag.group(3);
            if (tag.group(1).equals("/")) {
                for (int i = open.size() - 1; i >= 0; i--) if (open.get(i).tag().equals(name)) { open.subList(i, open.size()).clear(); break; }
            } else if (!attrs.endsWith("/") && !name.equals("img") && !name.equals("input") && !name.equals("br") && !name.equals("meta")) {
                Matcher idm = Pattern.compile("id='([^']*)'").matcher(attrs);
                Matcher cls = Pattern.compile("class='([^']*)'").matcher(attrs);
                open.add(new Element(name, idm.find() ? idm.group(1) : "",
                        cls.find() ? List.of(cls.group(1).split(" ")) : List.of()));
            }
        }
        // The last tag read is the one carrying the id (cut just after its first character, so it's open).
        if (open.isEmpty() || !open.get(open.size() - 1).id().equals(id)) {
            Matcher last = Pattern.compile("<([a-z0-9]+)[^<]*$").matcher(html.substring(0, at));
            assertTrue(last.find());
            open.add(new Element(last.group(1), id, List.of()));
        }
        return open;
    }

    /** Whether a selector such as ".brand>div small" picks the last element of path. */
    private static boolean selects(String selector, List<Element> path) {
        String[] parts = selector.trim().replace(">", " > ").trim().split("\\s+");
        int el = path.size() - 1;
        if (!path.get(el).matches(parts[parts.length - 1].replaceAll(":[a-z-]+(\\(.*\\))?", ""))) return false;
        for (int p = parts.length - 2; p >= 0; p--) {
            boolean child = parts[p].equals(">");
            if (child) p--;
            String compound = parts[p].replaceAll(":[a-z-]+(\\(.*\\))?", "");
            if (child) {
                if (--el < 0 || !path.get(el).matches(compound)) return false;
            } else {
                do { if (--el < 0) return false; } while (!path.get(el).matches(compound));
            }
        }
        return true;
    }

    /** Every style rule's selector and body, inside @media blocks too. */
    private static List<String[]> rules() {
        String html = CompanionPage.HTML;
        String css = html.substring(html.indexOf("<style>") + 7, html.indexOf("</style>"));
        css = css.replaceAll("@media[^{]*\\{", "");
        List<String[]> out = new ArrayList<>();
        Matcher rule = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(css);
        while (rule.find()) out.add(new String[]{rule.group(1).trim(), rule.group(2)});
        return out;
    }

    @Test
    public void theModelAndAddressLineIsNeverCutOff() {
        List<Element> path = pathTo("tvModel");
        assertTrue("the line sits in the header", path.stream().anyMatch(e -> e.classes().contains("brand")));
        int reaching = 0;
        for (String[] rule : rules()) {
            for (int depth = path.size(); depth >= 1; depth--) {
                List<Element> upTo = path.subList(0, depth);
                boolean onIt = depth == path.size();
                for (String selector : rule[0].split(",")) {
                    if (!selects(selector, upTo)) continue;
                    reaching++;
                    String body = rule[1].replace(" ", "");
                    // white-space is inherited, so a nowrap on the header around the line keeps it on one line too.
                    assertFalse(selector + " keeps the line from wrapping", body.contains("white-space:nowrap") || body.contains("white-space:pre;"));
                    if (onIt) {
                        assertFalse(selector + " cuts the line off with …", body.contains("text-overflow:ellipsis"));
                        assertFalse(selector + " hides what doesn't fit", body.contains("overflow:hidden") || body.contains("-webkit-line-clamp"));
                    }
                }
            }
        }
        assertTrue("the test found the line's own style rules", reaching >= 3);
    }

    @Test
    public void theSelectorMatcherFindsTheLinesOwnRule() {
        List<Element> path = pathTo("tvModel");
        assertTrue(selects(".brand small", path));
        assertTrue(selects("aside .brand>div small", path));
        assertFalse(selects(".brand>small", path));
        assertFalse(selects("nav a", path));
    }
}
