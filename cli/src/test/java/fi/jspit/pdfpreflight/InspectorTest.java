package fi.jspit.pdfpreflight;

import static fi.jspit.pdfpreflight.Samples.name;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InspectorTest {
    @TempDir Path folder;

    @BeforeAll
    static void quiet() {
        Main.quietLibraries();
    }

    @FunctionalInterface
    private interface Edit {
        void apply(Samples.Builder b) throws IOException;
    }

    private DocumentReport inspect(Path file, Limits limits) throws Exception {
        byte[] before = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
        DocumentReport r = new Inspector(limits).inspect(file, file.getFileName().toString());
        if (before != null) assertArrayEquals(before, Files.readAllBytes(file), "the document may not change");
        return r;
    }

    private DocumentReport inspect(Path file) throws Exception {
        return inspect(file, Limits.DEFAULT);
    }

    private DocumentReport make(Edit edit) throws Exception {
        return make(edit, Limits.DEFAULT);
    }

    private DocumentReport make(Edit edit, Limits limits) throws Exception {
        try (Samples.Builder b = new Samples.Builder()) {
            edit.apply(b);
            return inspect(b.save(folder.resolve("made.pdf")), limits);
        }
    }

    private static Finding find(DocumentReport r, Checks.Check check) {
        assertNull(r.problem());
        return r.findings().stream().filter(f -> f.check().equals(check.id())).findFirst().orElseThrow();
    }

    private static void is(DocumentReport r, Checks.Check check, Status status, String... words) {
        Finding f = find(r, check);
        assertEquals(status, f.status(), f.toString());
        for (String w : words) assertTrue(f.message().contains(w) || f.evidence().stream().anyMatch(e -> Reports.place(e).contains(w)), () -> w + " in " + f);
    }

    @Test
    void everythingIsFoundInAGoodDocument() throws Exception {
        DocumentReport r = inspect(Samples.accessible(folder.resolve("a.pdf")));
        assertEquals(2, r.pages());
        assertEquals("1.7", r.pdfVersion());
        assertEquals("PDF/UA-1", r.pdfUaClaim());
        assertEquals(Checks.ALL.stream().map(Checks.Check::id).sorted().toList(), r.findings().stream().map(Finding::check).sorted().toList());
        assertEquals(Checks.TITLE.id(), r.findings().getFirst().check());
        List<String> unchecked = r.findings().stream().filter(f -> f.status() == Status.NOT_CHECKED).map(Finding::check).toList();
        assertEquals(List.of(Checks.FIELDS.id(), Checks.TAB_ORDER.id()), unchecked);
        assertEquals(Checks.ALL.size() - 2, r.count(Status.FOUND), r.findings().toString());
        is(r, Checks.TITLE, Status.FOUND, "Visitors of the example library");
        is(r, Checks.LANGUAGE, Status.FOUND, "en-GB");
        is(r, Checks.HEADINGS, Status.FOUND, "4 headings");
    }

    @Test
    void withoutTagsTheRestIsNotChecked() throws Exception {
        DocumentReport r = inspect(Samples.untagged(folder.resolve("u.pdf")));
        for (var c : List.of(Checks.XMP, Checks.LANGUAGE, Checks.MARKED, Checks.TREE, Checks.SHOW_TITLE)) is(r, c, Status.MISSING);
        for (var c : List.of(Checks.WELL_FORMED, Checks.ROLES, Checks.HEADINGS, Checks.FIGURES, Checks.TABLES)) is(r, c, Status.NOT_CHECKED, "needs tags");
        is(r, Checks.TITLE, Status.WARNING, "looks like a file name");
        is(r, Checks.TEXT, Status.FOUND);
    }

    @Test
    void mistakesAreFoundWithTheirPlaces() throws Exception {
        DocumentReport r = inspect(Samples.faulty(folder.resolve("f.pdf")));
        is(r, Checks.TITLE, Status.WARNING, "different titles");
        is(r, Checks.LANGUAGE, Status.WARNING, "english");
        is(r, Checks.ROLES, Status.WARNING, "Page 1, Document > Fancy: “Fancy”");
        is(r, Checks.HEADINGS, Status.WARNING, "Page 1, Document > H3: H3 comes after H1");
        is(r, Checks.TABLES, Status.WARNING, "Page 1, Document > Table: No header cells");
        is(r, Checks.FIGURES, Status.MISSING, "1 of 3 figures", "In 1 more", "chart2.png");
        assertEquals(new Evidence(2, "Document > Figure", null), find(r, Checks.FIGURES).evidence().getFirst());
        is(r, Checks.FIELDS, Status.MISSING, "Page 3, copies");
        assertEquals(1, find(r, Checks.FIELDS).evidenceTotal());
        is(r, Checks.TAB_ORDER, Status.WARNING, "Page 3");
    }

    @Test
    void languageCodes() {
        for (String ok : List.of("fi", "en-GB", "sv-FI", "zh-Hant-TW", "de-CH-1996", "x-own", "FI")) assertTrue(Inspection.languageLooksRight(ok), ok);
        for (String no : List.of("english language", "e", "en_GB", "suomi, ruotsi", "<b>", "en-", "123")) assertTrue(!Inspection.languageLooksRight(no), no);
    }

    @Test
    void titles() throws Exception {
        is(make(b -> b.title("Report", "Report", null)), Checks.TITLE, Status.FOUND);
        is(make(b -> b.title(null, "Report", null)), Checks.TITLE, Status.WARNING, "only in the old");
        is(make(b -> b.title("  ", null, null)), Checks.TITLE, Status.MISSING);
        is(make(b -> b.title("untitled 1", null, null)), Checks.TITLE, Status.WARNING);
        // As attributes, which other programs write.
        DocumentReport r = make(b -> b.xmp("<rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#'><rdf:Description xmlns:dc='http://purl.org/dc/elements/1.1/' xmlns:u='http://www.aiim.org/pdfua/ns/id/' u:part='2' dc:title='Short'/></rdf:RDF>"));
        is(r, Checks.TITLE, Status.FOUND, "Short");
        assertEquals("PDF/UA-2", r.pdfUaClaim());
    }

    @Test
    void metadataCannotReadOtherFiles() throws Exception {
        Path secret = Files.writeString(folder.resolve("secret.txt"), "TOP-SECRET");
        DocumentReport r = make(b -> b.xmp("<!DOCTYPE x [<!ENTITY s SYSTEM '" + secret.toUri() + "'>]><rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#' xmlns:dc='http://purl.org/dc/elements/1.1/'><dc:title>&s;</dc:title></rdf:RDF>"));
        assertTrue(!Reports.json(List.of(r), java.time.Instant.EPOCH).contains("TOP-SECRET"));
        is(make(b -> b.xmp("<not closed")), Checks.XMP, Status.WARNING, "malformed");
    }

    @Test
    void headings() throws Exception {
        is(make(b -> { b.tagged(); b.text(null, "H2", "Two", 12); }), Checks.HEADINGS, Status.WARNING, "first heading is H2");
        is(make(b -> { b.tagged(); b.text(null, "P", "Text", 12); }), Checks.HEADINGS, Status.WARNING, "no heading tags");
        is(make(b -> { b.tagged(); for (String h : List.of("H1", "H2", "H3", "H2", "H1", "H2")) b.text(null, h, h, 12); }), Checks.HEADINGS, Status.FOUND, "6 headings");
        is(make(b -> { b.tagged(); b.text(null, "H1", "One", 12); b.text(null, "H", "Plain", 12); }), Checks.HEADINGS, Status.WARNING, "Both H");
        is(make(b -> { b.tagged(); b.element(null, "H1"); }), Checks.HEADINGS, Status.WARNING, "empty");
    }

    @Test
    void figures() throws Exception {
        is(make(b -> { b.tagged(); b.text(null, "P", "x", 12); b.picture(null, null, null); }), Checks.FIGURES, Status.WARNING, "no Figure tags");
        is(make(b -> { b.tagged(); b.text(null, "P", "x", 12); }), Checks.FIGURES, Status.NOT_CHECKED);
        is(make(b -> { b.tagged(); b.picture(null, "Figure", " "); }), Checks.FIGURES, Status.MISSING, "The alternate text is empty");
        is(make(b -> { b.tagged(); b.picture(null, "Figure", "Image 3"); }), Checks.FIGURES, Status.WARNING, "placeholder");
        is(make(b -> { b.tagged(); b.picture(null, "Formula", "a squared"); }), Checks.FIGURES, Status.FOUND);
        is(make(b -> { b.tagged(); b.picture(null, "Figure", null).setString(name("ActualText"), "Sale"); }), Checks.FIGURES, Status.FOUND);
        // The text of the outer element replaces what is inside it.
        is(make(b -> { b.tagged(); COSDictionary outer = b.element(null, "Figure"); outer.setString(name("Alt"), "Two maps"); b.picture(outer, "Figure", null); }), Checks.FIGURES, Status.FOUND, "2 figures");
    }

    @Test
    void roleMaps() throws Exception {
        is(make(b -> {
            b.tagged();
            COSDictionary map = new COSDictionary();
            map.setItem(name("A"), name("B"));
            map.setItem(name("B"), name("A"));
            map.setItem(name("Kuva"), name("Pic"));
            map.setItem(name("Pic"), name("Figure"));
            b.root.setItem(name("RoleMap"), map);
            b.element(null, "A");
            b.element(null, "Kuva");
        }), Checks.ROLES, Status.WARNING, "1 tag name", "goes in circles");
        // The types of PDF 2.0 through the map of a namespace.
        is(make(b -> {
            b.tagged();
            COSDictionary map = new COSDictionary();
            map.setItem(name("Otsikko"), name("H1"));
            COSDictionary ns = new COSDictionary();
            ns.setString(name("NS"), "urn:example");
            ns.setItem(name("RoleMapNS"), map);
            b.text(null, "Otsikko", "x", 12).setItem(name("NS"), ns);
        }), Checks.HEADINGS, Status.FOUND, "1 heading");
    }

    @Test
    void malformedTags() throws Exception {
        DocumentReport r = make(b -> {
            b.tagged();
            COSDictionary doc = b.element(null, "Document");
            b.element(doc, null);
            COSDictionary orphan = b.element(doc, "P");
            orphan.removeItem(COSName.P);
            COSDictionary wrong = b.element(doc, "P");
            wrong.setItem(COSName.P, orphan);
            COSDictionary loop = b.element(doc, "Sect");
            Samples.Builder.addKid(loop, doc);
            Samples.Builder.addKid(doc, Samples.string("text"));
            b.element(doc, "Span").setString(COSName.LANG, "not a language");
        });
        is(r, Checks.WELL_FORMED, Status.WARNING, "no type", "does not name its parent", "names another parent", "inside itself", "something else than a tag", "not a language code");
        assertEquals(6, find(r, Checks.WELL_FORMED).evidenceTotal());
        is(make(b -> { b.tagged(); b.catalog.setItem(name("StructTreeRoot"), COSInteger.ONE); }), Checks.TREE, Status.WARNING);
        is(make(b -> b.tagged()), Checks.TREE, Status.MISSING, "empty");
        is(make(b -> { b.tagged(); b.catalog.getCOSDictionary(name("MarkInfo")).setBoolean(name("Suspects"), true); }), Checks.MARKED, Status.WARNING);
    }

    @Test
    void aLimitIsNeverAGoodResult() throws Exception {
        Edit many = b -> {
            b.tagged();
            b.text(null, "H1", "One", 12);
            for (int i = 0; i < 30; i++) b.element(null, "P");
            b.picture(null, "Figure", null);
            for (int i = 0; i < 5; i++) b.newPage();
        };
        DocumentReport r = make(many, new Limits(10_000_000, 3, 20, 200, Duration.ofSeconds(30)));
        assertNull(r.pages(), "the number of pages is not known");
        for (var c : List.of(Checks.WELL_FORMED, Checks.ROLES, Checks.HEADINGS, Checks.FIGURES, Checks.TABLES, Checks.TEXT)) is(r, c, Status.NOT_CHECKED);
        is(r, Checks.TREE, Status.FOUND, "at least 20", "Only a part");
        // Deeper than the limit.
        r = make(b -> {
            b.tagged();
            COSDictionary e = null;
            for (int i = 0; i < 50; i++) e = b.element(e, "Div");
        }, new Limits(10_000_000, 10, 1000, 20, Duration.ofSeconds(30)));
        is(r, Checks.WELL_FORMED, Status.NOT_CHECKED, "Only a part");
    }

    @Test
    void evidenceIsCutButCounted() throws Exception {
        Finding f = find(make(b -> { b.tagged(); for (int i = 0; i < 70; i++) b.element(null, "Figure"); }), Checks.FIGURES);
        assertEquals(50, f.evidence().size());
        assertEquals(70, f.evidenceTotal());
        assertEquals("Figure[50]", f.evidence().getLast().element());
    }

    @Test
    void scannedPages() throws Exception {
        DocumentReport r = make(b -> {
            b.line("Text", 12, 50);
            b.newPage();
            b.picture(null, null, null);
        });
        is(r, Checks.TEXT, Status.WARNING, "1 page has", "Page 2");
        // A form object that is inside itself.
        r = make(b -> {
            PDFormXObject form = new PDFormXObject(b.document);
            form.setResources(new org.apache.pdfbox.pdmodel.PDResources());
            form.getResources().add(form);
            b.page.getResources().add(form);
        });
        is(r, Checks.TEXT, Status.FOUND);
    }

    @Test
    void formFields() throws Exception {
        is(make(b -> { b.field("a", "First name"); b.tabOrder(); }), Checks.FIELDS, Status.FOUND);
        is(make(b -> { b.field("a", "First name"); b.tabOrder(); }), Checks.TAB_ORDER, Status.FOUND);
        DocumentReport r = make(b -> {
            COSDictionary parent = b.field("person", null);
            COSDictionary child = new COSDictionary();
            child.setString(COSName.T, "phone");
            child.setItem(COSName.P, b.page);
            COSArray kids = new COSArray();
            kids.add(child);
            kids.add(parent);
            parent.setItem(COSName.KIDS, kids);
        });
        is(r, Checks.FIELDS, Status.MISSING, "Page 1, person.phone");
        is(make(b -> { b.field("a", "A"); b.catalog.getCOSDictionary(COSName.ACRO_FORM).setItem(name("XFA"), Samples.string("x")); }), Checks.FIELDS, Status.NOT_CHECKED, "XFA");
    }

    private Path encrypted(String user, boolean accessible) throws IOException {
        try (Samples.Builder b = new Samples.Builder()) {
            AccessPermission may = new AccessPermission();
            may.setCanExtractForAccessibility(accessible);
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", user, may);
            policy.setEncryptionKeyLength(256);
            b.document.protect(policy);
            return b.save(folder.resolve("encrypted.pdf"));
        }
    }

    @Test
    void encryptedDocuments() throws Exception {
        assertEquals(Problem.PASSWORD, inspect(encrypted("secret", true)).problem());
        is(inspect(encrypted("", true)), Checks.RESTRICTIONS, Status.FOUND, "is encrypted, and");
        is(inspect(encrypted("", false)), Checks.RESTRICTIONS, Status.WARNING, "forbids");
    }

    @Test
    void nothingInTheDocumentIsRun() throws Exception {
        Path target = folder.resolve("created-by-the-document");
        DocumentReport r = make(b -> {
            COSDictionary script = new COSDictionary();
            script.setItem(COSName.S, name("JavaScript"));
            script.setString(COSName.JS, "app.launchURL('http://127.0.0.1:9/');");
            COSDictionary launch = new COSDictionary();
            launch.setItem(COSName.S, name("Launch"));
            launch.setString(COSName.F, "touch " + target);
            script.setItem(COSName.NEXT, launch);
            b.catalog.setItem(COSName.OPEN_ACTION, script);
        });
        assertTrue(r.inspected());
        assertTrue(Files.notExists(target));
    }

    @Test
    void brokenFiles() throws Exception {
        Path good = Samples.accessible(folder.resolve("good.pdf"));
        byte[] bytes = Files.readAllBytes(good);
        assertEquals(Problem.UNREADABLE, inspect(folder.resolve("none.pdf")).problem());
        assertEquals(Problem.UNREADABLE, new Inspector(Limits.DEFAULT).inspect(folder, "folder").problem());
        assertEquals(Problem.NOT_A_PDF, inspect(Files.writeString(folder.resolve("text.pdf"), "Hello")).problem());
        assertEquals(Problem.NOT_A_PDF, inspect(Files.createFile(folder.resolve("empty.pdf"))).problem());
        assertEquals(Problem.MALFORMED, inspect(Files.writeString(folder.resolve("header.pdf"), "%PDF-1.7\n")).problem());
        assertEquals(Problem.TOO_LARGE, inspect(good, new Limits(100, 10, 10, 10, Duration.ofSeconds(5))).problem());
        assertEquals(Problem.TIME_LIMIT, inspect(good, new Limits(10_000_000, 10, 10, 10, Duration.ofNanos(1))).problem());
        // Cut or changed anywhere, a file gives a report or a problem, never an exception.
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 150; i++) {
            byte[] copy = i % 3 == 0 ? java.util.Arrays.copyOf(bytes, random.nextInt(bytes.length)) : bytes.clone();
            for (int j = 0; j < (i % 3) * 20 && copy.length > 20; j++) copy[10 + random.nextInt(copy.length - 10)] = (byte) random.nextInt(256);
            DocumentReport r = new Inspector(new Limits(10_000_000, 100, 1_000, 50, Duration.ofSeconds(10))).inspect(Files.write(folder.resolve("cut.pdf"), copy), "cut.pdf");
            assertTrue(r.problem() != Problem.TIME_LIMIT, "round " + i);
            assertTrue(r.inspected() == (r.findings().size() == Checks.ALL.size()), "round " + i);
        }
    }

    @Test
    void pagesInCircles() throws Exception {
        DocumentReport r = make(b -> {
            COSDictionary pages = b.catalog.getCOSDictionary(COSName.PAGES);
            pages.getCOSArray(COSName.KIDS).add(pages);
            b.document.getPages();
        });
        assertEquals(1, r.pages());
        assertTrue(new PDPage().getCOSObject().size() > 0);
    }
}
