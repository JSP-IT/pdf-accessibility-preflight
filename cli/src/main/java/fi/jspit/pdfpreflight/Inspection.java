package fi.jspit.pdfpreflight;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.xml.stream.XMLStreamException;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;

/** The checks of one open document. Works on the plain objects of the file, because a damaged one can have anything. */
final class Inspection {
    /** Thrown when the time for the document is over. */
    static final class OutOfTime extends RuntimeException {
        OutOfTime() {
            super(null, null, false, false);
        }
    }

    private static final COSName XOBJECT = COSName.getPDFName("XObject");
    private static final COSName TABS = COSName.getPDFName("Tabs");
    private static final COSName TU = COSName.getPDFName("TU");
    private static final COSName XFA = COSName.getPDFName("XFA");

    /** Language tags as in BCP 47, by their form only. No language has a code of more than three letters. */
    private static final Pattern LANGUAGE = Pattern.compile("(?i)([a-z]{2,3}(-[a-z]{3}){0,3}|x(-[a-z0-9]{1,8})+|i(-[a-z0-9]{2,8})+)(-[a-z0-9]{1,8})*");
    private static final Pattern FILE_NAME = Pattern.compile("(?i).*\\.(pdf|docx?|odt|rtf|xlsx?|pptx?|indd|tmp|txt|html?)");
    private static final Pattern PLACEHOLDER = Pattern.compile("(?i)(untitled|title|document|nimetön|asiakirja)[ \\d]*|(microsoft (word|excel|powerpoint)|presentation) - .*|slide 1|powerpoint presentation");

    private final PDDocument document;
    private final COSDictionary catalog;
    private final Limits limits;
    private final long deadline;
    private final List<Finding> findings = new ArrayList<>();
    private final Map<COSDictionary, Integer> pageNumbers = new IdentityHashMap<>();
    private final Evidences noTabOrder = new Evidences();
    private final Evidences onlyPictures = new Evidences();
    private int pages;
    private int pagesWithImages;
    private int pagesWithAnnotations;
    /** Some page or a part of the page tree was not looked at. */
    private boolean pagesCut;

    Inspection(PDDocument document, Limits limits, long deadline) {
        this.document = document;
        this.catalog = document.getDocumentCatalog().getCOSObject();
        this.limits = limits;
        this.deadline = deadline;
    }

    /** Collects the first places and counts the rest. */
    static final class Evidences {
        final List<Evidence> list = new ArrayList<>();
        int total;

        void add(Evidence e) {
            if (list.size() < Limits.EVIDENCE) list.add(e);
            total++;
        }

        boolean isEmpty() {
            return total == 0;
        }
    }

    DocumentReport report(String name, long bytes) {
        readPages();
        Xmp xmp = metadata();
        showTitle();
        language();
        restrictions();
        new TagTree(this, catalog, limits).check(pagesWithImages, pagesCut);
        fields();
        pageChecks();
        // What needs work comes first, and otherwise in the order of the list of checks.
        List<String> order = Checks.ALL.stream().map(Checks.Check::id).toList();
        List<Status> first = List.of(Status.MISSING, Status.WARNING, Status.FOUND, Status.NOT_CHECKED);
        findings.sort(Comparator.comparingInt((Finding f) -> first.indexOf(f.status())).thenComparingInt(f -> order.indexOf(f.check())));
        String claim = xmp == null || xmp.pdfUaPart() == null ? null : "PDF/UA-" + Text.clean(xmp.pdfUaPart(), 20);
        return new DocumentReport(name, bytes, pagesCut ? null : pages, String.valueOf(document.getVersion()), claim, null, findings);
    }

    void add(Checks.Check check, Status status, String message, Evidences evidence) {
        findings.add(new Finding(check.id(), check.title(), status, message, evidence.list, evidence.total));
    }

    void add(Checks.Check check, Status status, String message) {
        add(check, status, message, new Evidences());
    }

    void tick() {
        if (System.nanoTime() - deadline > 0 || Thread.currentThread().isInterrupted()) throw new OutOfTime();
    }

    static COSDictionary dictionary(COSBase value) {
        return value instanceof COSDictionary d ? d : null;
    }

    /** The page number of a page object, or null when it is not one of the pages that were read. */
    Integer pageNumber(COSDictionary page) {
        return page == null ? null : pageNumbers.get(page);
    }

    // Pages

    private record PageNode(COSDictionary node, COSDictionary resources) {}

    private void readPages() {
        Deque<PageNode> open = new ArrayDeque<>();
        Set<COSDictionary> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        COSDictionary root = dictionary(catalog.getDictionaryObject(COSName.PAGES));
        if (root != null) open.push(new PageNode(root, null));
        while (!open.isEmpty()) {
            tick();
            PageNode p = open.pop();
            if (!seen.add(p.node)) continue;
            COSDictionary own = dictionary(p.node.getDictionaryObject(COSName.RESOURCES));
            COSDictionary resources = own != null ? own : p.resources;
            if (p.node.getDictionaryObject(COSName.KIDS) instanceof COSArray kids && !COSName.PAGE.equals(p.node.getCOSName(COSName.TYPE))) {
                if (kids.size() > limits.pages() * 2L || open.size() > limits.pages() * 2L) pagesCut = true;
                else for (int i = kids.size() - 1; i >= 0; i--) {
                    COSDictionary kid = dictionary(kids.getObject(i));
                    if (kid != null) open.push(new PageNode(kid, resources));
                }
                continue;
            }
            if (pages == limits.pages()) {
                pagesCut = true;
                return;
            }
            pages++;
            pageNumbers.put(p.node, pages);
            page(p.node, resources);
        }
    }

    private void page(COSDictionary page, COSDictionary resources) {
        Contents contents = contents(resources);
        if (contents.images) {
            pagesWithImages++;
            if (!contents.fonts && !contents.cut) onlyPictures.add(Evidence.page(pages));
        }
        if (page.getDictionaryObject(COSName.ANNOTS) instanceof COSArray annotations && hasInteractive(annotations)) {
            pagesWithAnnotations++;
            if (!COSName.S.equals(page.getCOSName(TABS))) noTabOrder.add(Evidence.page(pages));
        }
    }

    private boolean hasInteractive(COSArray annotations) {
        for (int i = 0; i < Math.min(annotations.size(), 10_000); i++) {
            COSDictionary a = dictionary(annotations.getObject(i));
            if (a != null && !COSName.POPUP.equals(a.getCOSName(COSName.SUBTYPE))) return true;
        }
        return false;
    }

    private static final class Contents {
        boolean images;
        boolean fonts;
        boolean cut;
    }

    /** Looks for pictures and fonts in the resources, also inside form objects. The page contents are not read. */
    private Contents contents(COSDictionary resources) {
        Contents out = new Contents();
        if (resources == null) return out;
        Deque<COSDictionary> open = new ArrayDeque<>();
        Set<COSDictionary> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        open.push(resources);
        while (!open.isEmpty() && !(out.images && out.fonts)) {
            tick();
            COSDictionary r = open.pop();
            if (!seen.add(r)) continue;
            if (seen.size() > 1_000) {
                out.cut = true;
                break;
            }
            COSDictionary fonts = dictionary(r.getDictionaryObject(COSName.FONT));
            if (fonts != null && fonts.size() > 0) out.fonts = true;
            COSDictionary objects = dictionary(r.getDictionaryObject(XOBJECT));
            if (objects == null) continue;
            for (COSName key : objects.keySet()) {
                COSDictionary o = dictionary(objects.getDictionaryObject(key));
                if (o == null) continue;
                if (COSName.IMAGE.equals(o.getCOSName(COSName.SUBTYPE))) out.images = true;
                COSDictionary inner = dictionary(o.getDictionaryObject(COSName.RESOURCES));
                if (inner != null) open.push(inner);
            }
        }
        return out;
    }

    private void pageChecks() {
        String all = pagesCut ? " Only the first " + pages + " pages were looked at." : "";
        if (pagesWithAnnotations == 0) add(Checks.TAB_ORDER, Status.NOT_CHECKED, "There are no links, fields or other annotations." + all);
        else if (!noTabOrder.isEmpty()) add(Checks.TAB_ORDER, Status.WARNING, count(noTabOrder.total, "page with annotations does", "pages with annotations do") + " not follow the order of the tags." + all, noTabOrder);
        else add(Checks.TAB_ORDER, pagesCut ? Status.NOT_CHECKED : Status.FOUND, "All pages with annotations follow the order of the tags." + all);

        if (pages == 0) add(Checks.TEXT, Status.NOT_CHECKED, "No pages were found.");
        else if (!onlyPictures.isEmpty()) add(Checks.TEXT, Status.WARNING, count(onlyPictures.total, "page has", "pages have") + " pictures but no fonts, so there is probably no text to read. Text recognition may be needed." + all, onlyPictures);
        else add(Checks.TEXT, pagesCut ? Status.NOT_CHECKED : Status.FOUND, "No page has only pictures. The text itself was not read." + all);
    }

    static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    // Metadata and settings of the document

    private Xmp metadata() {
        Xmp xmp = null;
        if (catalog.getDictionaryObject(COSName.METADATA) instanceof COSStream stream) {
            try (InputStream in = stream.createInputStream()) {
                xmp = Xmp.read(in);
                add(Checks.XMP, Status.FOUND, "The document has XMP metadata.");
            } catch (IOException | XMLStreamException | RuntimeException e) {
                tick();
                add(Checks.XMP, Status.WARNING, "The XMP metadata is malformed and could not be read.");
            }
        } else {
            add(Checks.XMP, Status.MISSING, "The document has no XMP metadata.");
        }

        COSDictionary info = document.getDocument().getTrailer() == null ? null : dictionary(document.getDocument().getTrailer().getDictionaryObject(COSName.INFO));
        String old = info == null ? null : info.getString(COSName.TITLE);
        if (Text.blank(old)) old = null;
        String title = xmp == null ? null : xmp.title();
        String shown = title != null ? title : old;
        if (shown == null) add(Checks.TITLE, Status.MISSING, "The document has no title.");
        else {
            String quoted = "“" + Text.clean(shown, 200) + "”";
            if (PLACEHOLDER.matcher(shown.strip()).matches() || FILE_NAME.matcher(shown.strip()).matches()) add(Checks.TITLE, Status.WARNING, "The title looks like a file name or a default: " + quoted + ".");
            else if (title == null) add(Checks.TITLE, Status.WARNING, "The title is only in the old document information, not in the XMP metadata: " + quoted + ".");
            else if (old != null && !old.strip().equals(title)) add(Checks.TITLE, Status.WARNING, "The XMP metadata and the old document information have different titles: " + quoted + " and “" + Text.clean(old, 200) + "”.");
            else add(Checks.TITLE, Status.FOUND, quoted);
        }
        return xmp;
    }

    private void showTitle() {
        COSDictionary preferences = dictionary(catalog.getDictionaryObject(COSName.VIEWER_PREFERENCES));
        boolean on = preferences != null && preferences.getBoolean(COSName.DISPLAY_DOC_TITLE, false);
        add(Checks.SHOW_TITLE, on ? Status.FOUND : Status.MISSING, on ? "Viewers are asked to show the title." : "Viewers show the file name in place of the title.");
    }

    static boolean languageLooksRight(String language) {
        return language.length() <= 100 && LANGUAGE.matcher(language).matches();
    }

    private void language() {
        String language = catalog.getString(COSName.LANG);
        if (Text.blank(language)) add(Checks.LANGUAGE, Status.MISSING, "The document does not tell its language.");
        else if (!languageLooksRight(language)) add(Checks.LANGUAGE, Status.WARNING, "“" + Text.clean(language, 60) + "” is not a language code, such as fi or en-GB.");
        else add(Checks.LANGUAGE, Status.FOUND, "The language is " + language + ".");
    }

    private void restrictions() {
        if (!document.isEncrypted()) add(Checks.RESTRICTIONS, Status.FOUND, "The document is not encrypted.");
        else if (document.getCurrentAccessPermission().canExtractForAccessibility()) add(Checks.RESTRICTIONS, Status.FOUND, "The document is encrypted, and assistive technology may read it.");
        else add(Checks.RESTRICTIONS, Status.WARNING, "The document is encrypted and forbids reading its text, also for assistive technology.");
    }

    // Form fields

    private record Field(COSDictionary field, String name, boolean described, int depth) {}

    private void fields() {
        COSDictionary form = dictionary(catalog.getDictionaryObject(COSName.ACRO_FORM));
        COSArray roots = form != null && form.getDictionaryObject(COSName.FIELDS) instanceof COSArray a ? a : null;
        String xfa = form != null && form.getDictionaryObject(XFA) != null ? " The XFA form in the file was not checked." : "";
        if (roots == null || roots.size() == 0) {
            add(Checks.FIELDS, Status.NOT_CHECKED, "There are no ordinary form fields." + xfa);
            return;
        }
        Evidences missing = new Evidences();
        int fields = 0;
        boolean cut = false;
        Deque<Field> open = new ArrayDeque<>();
        Set<COSDictionary> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        cut |= push(open, roots, new Field(null, "", false, 0));
        while (!open.isEmpty()) {
            tick();
            Field f = open.pop();
            if (!seen.add(f.field)) continue;
            if (seen.size() > limits.elements()) {
                cut = true;
                break;
            }
            String own = f.field.getString(COSName.T);
            // A child without a name is only a place where the parent is drawn.
            String name = own == null ? f.name : f.name.isEmpty() ? Text.clean(own, 60) : Text.clean(f.name + "." + own, 120);
            boolean described = f.described || !Text.blank(f.field.getString(TU));
            COSArray kids = f.field.getDictionaryObject(COSName.KIDS) instanceof COSArray k ? k : null;
            if (kids != null && kids.size() > 0 && hasNamed(kids)) {
                if (f.depth >= limits.depth()) cut = true;
                else cut |= push(open, kids, new Field(null, name, false, f.depth + 1));
                continue;
            }
            fields++;
            if (!described) missing.add(new Evidence(fieldPage(f.field, kids), name.isEmpty() ? null : name, null));
        }
        String all = (cut ? " Only a part of the fields was looked at." : "") + xfa;
        if (!missing.isEmpty()) add(Checks.FIELDS, Status.MISSING, count(missing.total, "form field has", "form fields have") + " no description." + all, missing);
        else add(Checks.FIELDS, cut || !xfa.isEmpty() ? Status.NOT_CHECKED : Status.FOUND, count(fields, "form field has a description.", "form fields all have a description.") + all);
    }

    private boolean push(Deque<Field> open, COSArray kids, Field parent) {
        if (kids.size() > limits.elements()) return true;
        for (int i = kids.size() - 1; i >= 0; i--) {
            COSDictionary kid = dictionary(kids.getObject(i));
            if (kid != null) open.push(new Field(kid, parent.name, parent.described, parent.depth));
        }
        return false;
    }

    private static boolean hasNamed(COSArray kids) {
        COSDictionary first = dictionary(kids.getObject(0));
        return first != null && first.getDictionaryObject(COSName.T) != null;
    }

    private Integer fieldPage(COSDictionary field, COSArray kids) {
        Integer page = pageNumber(dictionary(field.getDictionaryObject(COSName.P)));
        COSDictionary widget = page == null && kids != null && kids.size() > 0 ? dictionary(kids.getObject(0)) : null;
        return widget == null ? page : pageNumber(dictionary(widget.getDictionaryObject(COSName.P)));
    }
}
