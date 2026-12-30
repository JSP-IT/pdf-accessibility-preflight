package fi.jspit.pdfpreflight;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNull;

/** Walks through the tag tree once, without calling itself, and draws the conclusions about it. */
final class TagTree {
    private static final COSName STRUCT_TREE_ROOT = COSName.getPDFName("StructTreeRoot");
    private static final COSName ROLE_MAP = COSName.getPDFName("RoleMap");
    private static final COSName ROLE_MAP_NS = COSName.getPDFName("RoleMapNS");
    private static final COSName ACTUAL_TEXT = COSName.getPDFName("ActualText");
    private static final COSName ALT = COSName.getPDFName("Alt");
    private static final COSName MARK_INFO = COSName.getPDFName("MarkInfo");
    private static final COSName MARKED = COSName.getPDFName("Marked");
    private static final COSName SUSPECTS = COSName.getPDFName("Suspects");
    private static final COSName PG = COSName.getPDFName("Pg");
    private static final COSName NS = COSName.getPDFName("NS");
    private static final String MATHML = "http://www.w3.org/1998/Math/MathML";

    /** The standard types of PDF 1.7 and PDF 2.0. H1, H2 and so on are recognised by their form. */
    private static final Set<String> STANDARD = Set.of(
        "Document", "DocumentFragment", "Part", "Art", "Sect", "Div", "Aside", "BlockQuote", "Caption", "TOC", "TOCI", "Index", "NonStruct", "Private",
        "Title", "P", "H", "L", "LI", "Lbl", "LBody", "Table", "TR", "TH", "TD", "THead", "TBody", "TFoot", "Span", "Quote", "Note", "FENote", "Reference",
        "BibEntry", "Code", "Link", "Annot", "Sub", "Em", "Strong", "Ruby", "RB", "RT", "RP", "Warichu", "WT", "WP", "Figure", "Formula", "Form", "Artifact");
    private static final Pattern LEVEL = Pattern.compile("H[1-9]\\d{0,3}");
    private static final Pattern POOR_TEXT = Pattern.compile("(?i)(image|picture|figure|graphic|graphics|photo|logo|alt|alt text|kuva|kuvio|kaavio)[ \\d.]*|.*\\.(png|jpe?g|gif|bmp|tiff?|svg|emf|wmf|eps)");

    /** An element on the way. Its path is written only when it is needed as evidence. */
    private static final class Node {
        final COSDictionary element;
        final Node parent;
        final int depth;
        String type = "?";
        int number;
        Integer page;
        boolean covered;
        Table table;
        Map<String, Integer> children;

        Node(COSDictionary element, Node parent, int depth) {
            this.element = element;
            this.parent = parent;
            this.depth = depth;
        }

        String path() {
            Deque<String> parts = new ArrayDeque<>();
            int steps = 0;
            for (Node n = this; n != null && n.element != null; n = n.parent) {
                if (++steps > 8) {
                    parts.push("…");
                    break;
                }
                parts.push(n.number > 1 ? n.type + "[" + n.number + "]" : n.type);
            }
            return String.join(" > ", parts);
        }

        Evidence evidence(String note) {
            return new Evidence(page, path(), note);
        }
    }

    private static final class Table {
        final Node node;
        boolean rows;
        boolean headers;

        Table(Node node) {
            this.node = node;
        }
    }

    private final Inspection inspection;
    private final COSDictionary catalog;
    private final Limits limits;
    private final Inspection.Evidences malformed = new Inspection.Evidences();
    private final Inspection.Evidences roles = new Inspection.Evidences();
    private final Inspection.Evidences headingProblems = new Inspection.Evidences();
    private final Inspection.Evidences noText = new Inspection.Evidences();
    private final Inspection.Evidences poorText = new Inspection.Evidences();
    private final Inspection.Evidences noHeaders = new Inspection.Evidences();
    private final Deque<Table> tables = new ArrayDeque<>();
    private final Set<String> reportedRoles = new HashSet<>();
    private int elements;
    private int headings;
    private int figures;
    private int lastLevel;
    private boolean plainHeadings;
    private boolean levelHeadings;
    private boolean cut;

    TagTree(Inspection inspection, COSDictionary catalog, Limits limits) {
        this.inspection = inspection;
        this.catalog = catalog;
        this.limits = limits;
    }

    void check(int pagesWithImages, boolean pagesCut) {
        COSDictionary mark = Inspection.dictionary(catalog.getDictionaryObject(MARK_INFO));
        boolean marked = mark != null && mark.getBoolean(MARKED, false);
        COSBase value = catalog.getDictionaryObject(STRUCT_TREE_ROOT);
        COSDictionary root = Inspection.dictionary(value);

        if (!marked) inspection.add(Checks.MARKED, Status.MISSING, "The file does not say that it is tagged.");
        else if (mark.getBoolean(SUSPECTS, false)) inspection.add(Checks.MARKED, Status.WARNING, "The file says that it is tagged, and also that some tags may be wrong (Suspects).");
        else inspection.add(Checks.MARKED, Status.FOUND, "The file says that it is tagged.");

        if (root == null) {
            if (value == null || value == COSNull.NULL) inspection.add(Checks.TREE, Status.MISSING, "The document has no tags. A screen reader has to guess the structure and the reading order.");
            else inspection.add(Checks.TREE, Status.WARNING, "The place of the tag tree has something else.");
            withoutTags();
            return;
        }
        walk(root);
        if (elements == 0) {
            inspection.add(Checks.TREE, malformed.isEmpty() ? Status.MISSING : Status.WARNING, "The tag tree is empty.", malformed);
            withoutTags();
            return;
        }
        String all = cut ? " Only a part of the tag tree was looked at." : "";
        inspection.add(Checks.TREE, Status.FOUND, "The tag tree has " + (cut ? "at least " : "") + Inspection.count(elements, "element.", "elements.") + all);
        conclude(Checks.WELL_FORMED, malformed, "malformed place", "malformed places", "in the tag tree.", "Every tag has a type and one parent.", all);
        conclude(Checks.ROLES, roles, "tag name", "tag names", "without a standard type.", "All tag types are standard or lead to a standard type.", all);
        headings(all);
        figures(pagesWithImages, pagesCut, all);
        tables(all);
    }

    private void withoutTags() {
        for (Checks.Check c : new Checks.Check[] {Checks.WELL_FORMED, Checks.ROLES, Checks.HEADINGS, Checks.FIGURES, Checks.TABLES}) {
            inspection.add(c, Status.NOT_CHECKED, "This needs tags, and the document has none that can be read.");
        }
    }

    private void conclude(Checks.Check check, Inspection.Evidences problems, String one, String many, String end, String good, String all) {
        if (!problems.isEmpty()) inspection.add(check, Status.WARNING, Inspection.count(problems.total, one, many) + " " + end + all, problems);
        else if (cut) inspection.add(check, Status.NOT_CHECKED, "Nothing wrong in the part that was looked at." + all);
        else inspection.add(check, Status.FOUND, good);
    }

    private void headings(String all) {
        if (headings == 0) {
            if (cut) inspection.add(Checks.HEADINGS, Status.NOT_CHECKED, "No heading tags in the part that was looked at." + all);
            else inspection.add(Checks.HEADINGS, Status.WARNING, "There are no heading tags. That is right only for a short document without headings.");
            return;
        }
        if (plainHeadings && levelHeadings) headingProblems.add(Evidence.note("Both H and numbered headings (H1, H2…) are used"));
        conclude(Checks.HEADINGS, headingProblems, "problem", "problems", "in " + Inspection.count(headings, "heading.", "headings."),
            Inspection.count(headings, "heading, and its level is in order.", "headings, and no level is skipped."), all);
    }

    private void figures(int pagesWithImages, boolean pagesCut, String all) {
        if (figures == 0) {
            if (cut) inspection.add(Checks.FIGURES, Status.NOT_CHECKED, "No figure tags in the part that was looked at." + all);
            else if (pagesWithImages > 0) inspection.add(Checks.FIGURES, Status.WARNING, Inspection.count(pagesWithImages, "page has", "pages have") + " pictures, but there are no Figure tags. That is right only when every picture is decoration.");
            else inspection.add(Checks.FIGURES, Status.NOT_CHECKED, "There are no Figure tags, and no pictures were noticed" + (pagesCut ? " in the pages that were looked at" : "") + ". Drawings made of lines were not looked for.");
            return;
        }
        if (!noText.isEmpty()) {
            Inspection.Evidences both = new Inspection.Evidences();
            noText.list.forEach(both::add);
            poorText.list.forEach(both::add);
            both.total = noText.total + poorText.total;
            String poor = poorText.isEmpty() ? "" : " In " + poorText.total + " more the text looks like a file name or a placeholder.";
            inspection.add(Checks.FIGURES, Status.MISSING, noText.total + " of " + Inspection.count(figures, "figure", "figures") + (noText.total == 1 ? " has" : " have") + " no alternate text." + poor + all, both);
        } else {
            conclude(Checks.FIGURES, poorText, "alternate text", "alternate texts", "that looks like a file name or a placeholder.",
                Inspection.count(figures, "figure has an alternate text.", "figures all have an alternate text."), all);
        }
    }

    private void tables(String all) {
        if (tables.isEmpty()) {
            inspection.add(Checks.TABLES, Status.NOT_CHECKED, cut ? "No Table tags in the part that was looked at." + all : "There are no Table tags.");
            return;
        }
        for (Table t : tables) {
            if (!t.rows) noHeaders.add(t.node.evidence("No rows (TR)"));
            else if (!t.headers) noHeaders.add(t.node.evidence("No header cells (TH)"));
        }
        conclude(Checks.TABLES, noHeaders, "table", "tables", "without rows or header cells.", Inspection.count(tables.size(), "table has header cells.", "tables all have header cells."), all);
    }

    private void walk(COSDictionary root) {
        COSDictionary roleMap = Inspection.dictionary(root.getDictionaryObject(ROLE_MAP));
        Set<COSDictionary> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.add(root);
        Deque<Node> open = new ArrayDeque<>();
        Node top = new Node(null, null, 0);
        push(open, root, top);
        while (!open.isEmpty()) {
            inspection.tick();
            Node n = open.pop();
            if (elements >= limits.elements()) {
                cut = true;
                return;
            }
            name(n);
            if (!seen.add(n.element)) {
                malformed.add(n.evidence("This tag is in more than one place, or inside itself"));
                continue;
            }
            elements++;
            visit(n, root, roleMap);
            if (n.element.getDictionaryObject(COSName.K) != null) {
                if (n.depth >= limits.depth()) cut = true;
                else push(open, n.element, n);
            }
        }
    }

    /** Gives the element its type as written in the file and its number among the same types under the parent. */
    private static void name(Node n) {
        if (n.element.getDictionaryObject(COSName.S) instanceof COSName s) n.type = Text.clean(s.getName(), 40);
        if (n.parent.children == null) n.parent.children = new HashMap<>();
        n.number = n.parent.children.merge(n.type, 1, Integer::sum);
        n.page = n.parent.page;
    }

    private void visit(Node n, COSDictionary root, COSDictionary roleMap) {
        Integer own = ownPage(n.element);
        if (own != null) n.page = own;
        COSDictionary above = n.parent.element == null ? root : n.parent.element;
        COSBase type = n.element.getDictionaryObject(COSName.S);
        if (!(type instanceof COSName)) malformed.add(n.evidence("The tag has no type (S)"));
        COSBase p = n.element.getDictionaryObject(COSName.P);
        if (p != above) malformed.add(n.evidence(p == null ? "The tag does not name its parent (P)" : "The tag names another parent (P)"));
        String language = n.element.getString(COSName.LANG);
        if (language != null && !language.isEmpty() && !Inspection.languageLooksRight(language)) malformed.add(n.evidence("“" + Text.clean(language, 40) + "” is not a language code"));

        boolean described = !Text.blank(n.element.getString(ALT)) || !Text.blank(n.element.getString(ACTUAL_TEXT));
        n.covered = n.parent.covered;
        n.table = n.parent.table;
        // The table itself seldom tells its page, but its cells do.
        if (n.table != null && n.table.node.page == null) n.table.node.page = n.page;
        String role = type instanceof COSName s ? role(n, s.getName(), roleMap) : null;
        if (role != null) {
            if (role.equals("Figure") || role.equals("Formula")) figure(n, described);
            else if (role.equals("H") || LEVEL.matcher(role).matches()) heading(n, role);
            else if (role.equals("Table")) {
                n.table = new Table(n);
                tables.add(n.table);
            } else if (n.table != null) {
                if (role.equals("TR")) n.table.rows = true;
                if (role.equals("TH")) n.table.headers = true;
            }
        }
        // What is inside an element with a text of its own is replaced by that text.
        n.covered |= described;
    }

    private Integer ownPage(COSDictionary element) {
        Integer page = inspection.pageNumber(Inspection.dictionary(element.getDictionaryObject(PG)));
        if (page != null) return page;
        COSBase k = element.getDictionaryObject(COSName.K);
        if (k instanceof COSArray a && a.size() > 0) k = a.getObject(0);
        COSDictionary kid = Inspection.dictionary(k);
        // Only a reference to contents: another tag tells its own page.
        return kid == null || kid.getDictionaryObject(COSName.S) != null ? null : inspection.pageNumber(Inspection.dictionary(kid.getDictionaryObject(PG)));
    }

    private void figure(Node n, boolean described) {
        figures++;
        if (n.covered) return;
        if (!described) {
            boolean empty = n.element.getString(ALT) != null;
            noText.add(n.evidence(empty ? "The alternate text is empty" : null));
            return;
        }
        String text = n.element.getString(ALT);
        if (!Text.blank(text) && POOR_TEXT.matcher(text.strip()).matches()) poorText.add(n.evidence("“" + Text.clean(text, 80) + "”"));
    }

    private void heading(Node n, String role) {
        headings++;
        if (n.element.getDictionaryObject(COSName.K) == null) headingProblems.add(n.evidence("The heading is empty"));
        if (role.equals("H")) {
            plainHeadings = true;
            return;
        }
        levelHeadings = true;
        int level = Integer.parseInt(role.substring(1));
        if (lastLevel == 0 && level != 1) headingProblems.add(n.evidence("The first heading is " + role + ", not H1"));
        else if (lastLevel != 0 && level > lastLevel + 1) headingProblems.add(n.evidence(role + " comes after H" + lastLevel));
        lastLevel = level;
    }

    private static boolean standard(String type) {
        return STANDARD.contains(type) || LEVEL.matcher(type).matches();
    }

    /** The standard type of an element, or null. Follows the map of its namespace first, and then that of the document. */
    private String role(Node n, String type, COSDictionary roleMap) {
        COSDictionary namespace = Inspection.dictionary(n.element.getDictionaryObject(NS));
        if (namespace != null) {
            if (MATHML.equals(namespace.getString(NS))) return "MathML";
            COSDictionary map = Inspection.dictionary(namespace.getDictionaryObject(ROLE_MAP_NS));
            COSBase to = map == null ? null : map.getDictionaryObject(COSName.getPDFName(type));
            if (to instanceof COSArray a && a.size() > 0) to = a.getObject(0);
            if (to instanceof COSName name && standard(name.getName())) return name.getName();
        }
        String now = type;
        for (int step = 0; step < 20; step++) {
            if (standard(now)) return now;
            COSBase to = roleMap == null ? null : roleMap.getDictionaryObject(COSName.getPDFName(now));
            if (!(to instanceof COSName next)) {
                if (reportedRoles.size() < 1_000 && reportedRoles.add(type)) roles.add(n.evidence("“" + Text.clean(type, 60) + "” does not lead to a standard type"));
                return null;
            }
            now = next.getName();
        }
        if (reportedRoles.size() < 1_000 && reportedRoles.add(type)) roles.add(n.evidence("The map of “" + Text.clean(type, 60) + "” goes in circles"));
        return null;
    }

    private void push(Deque<Node> open, COSDictionary parent, Node node) {
        COSBase k = parent.getDictionaryObject(COSName.K);
        if (k == null) return;
        if (!(k instanceof COSArray kids)) {
            kid(open, k, node);
            return;
        }
        if (kids.size() > limits.elements() * 5L || open.size() > limits.elements() * 5L) {
            cut = true;
            return;
        }
        for (int i = kids.size() - 1; i >= 0; i--) kid(open, kids.getObject(i), node);
    }

    private void kid(Deque<Node> open, COSBase kid, Node parent) {
        if (kid instanceof COSDictionary d) {
            COSName type = d.getCOSName(COSName.TYPE);
            // References to marked contents and to objects such as links.
            boolean reference = type != null && (type.getName().equals("MCR") || type.getName().equals("OBJR"));
            if (!reference) open.push(new Node(d, parent, parent.depth + 1));
            return;
        }
        if (kid instanceof COSInteger && parent.element != null) return;
        String note = kid == null || kid == COSNull.NULL ? "A child of the tag is missing from the file" : "A child of the tag is something else than a tag";
        malformed.add(parent.element == null ? Evidence.note(note) : parent.evidence(note));
    }
}
