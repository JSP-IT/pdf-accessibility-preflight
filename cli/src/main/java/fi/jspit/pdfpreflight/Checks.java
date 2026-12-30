package fi.jspit.pdfpreflight;

import java.util.List;

/** The names of the checks, and what no program can check. */
public final class Checks {
    public record Check(String id, String title, String explanation) {}

    public static final Check TITLE = new Check("metadata.title", "Document title", "Screen readers read the title first. It must be in the XMP metadata (dc:title).");
    public static final Check XMP = new Check("metadata.xmp", "XMP metadata", "The metadata where the title and the PDF/UA identifier belong.");
    public static final Check SHOW_TITLE = new Check("viewer.show-title", "Title shown in the window", "Asks the viewer to show the title in place of the file name (DisplayDocTitle).");
    public static final Check LANGUAGE = new Check("document.language", "Document language", "Tells a screen reader which voice to use (Lang).");
    public static final Check RESTRICTIONS = new Check("security.restrictions", "Access for assistive technology", "An encrypted file can forbid reading its text for accessibility.");
    public static final Check MARKED = new Check("tags.marked", "Marked as tagged", "The file says that its content is tagged (MarkInfo).");
    public static final Check TREE = new Check("tags.tree", "Tag tree", "The structure that gives headings, lists, tables and the reading order.");
    public static final Check WELL_FORMED = new Check("tags.well-formed", "Structure of the tag tree", "Tags must have a type and one parent, and must not go in circles.");
    public static final Check ROLES = new Check("tags.roles", "Known tag types", "Own tag names must lead to a standard type (RoleMap).");
    public static final Check HEADINGS = new Check("headings.structure", "Headings", "Headings start from H1 and do not skip levels downwards.");
    public static final Check FIGURES = new Check("figures.alternate-text", "Alternate text of figures", "Every Figure and Formula tag has a text for those who cannot see it.");
    public static final Check TABLES = new Check("tables.headers", "Header cells of tables", "Every table has rows, and at least one header cell (TH).");
    public static final Check FIELDS = new Check("forms.names", "Names of form fields", "Every form field has a description for a screen reader (TU).");
    public static final Check TAB_ORDER = new Check("pages.tab-order", "Tab order of pages", "Pages with links or fields move in the order of the tags (Tabs = S).");
    public static final Check TEXT = new Check("pages.text", "Text and not only pictures", "A page with pictures but no fonts is probably a scan without text.");

    public static final List<Check> ALL = List.of(
        TITLE, XMP, SHOW_TITLE, LANGUAGE, RESTRICTIONS, MARKED, TREE, WELL_FORMED, ROLES, HEADINGS, FIGURES, TABLES, FIELDS, TAB_ORDER, TEXT);

    /** What a person must look at in every document. */
    public static final List<String> HUMAN_REVIEW = List.of(
        "Does the reading order make sense from beginning to end?",
        "Is everything meaningful tagged, and is decoration marked as an artifact?",
        "Do the tags match what they look like: headings, lists, tables, quotes?",
        "Do the alternate texts tell what the figures mean here?",
        "Do the title and the language match the content, also in passages of another language?",
        "Is the contrast of texts and graphics high enough, and does nothing depend on colour alone?",
        "Do links and form fields tell where they lead and what is asked?",
        "Can the document be read and used with a keyboard and a screen reader?");

    public static final String NOTICE =
        "This is an automatic look at the structure of the file. It does not show that a document is accessible or that it meets PDF/UA or WCAG. A person must review it.";

    private Checks() {}
}
