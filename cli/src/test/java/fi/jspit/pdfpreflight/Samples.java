package fi.jspit.pdfpreflight;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.TimeZone;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.documentinterchange.markedcontent.PDPropertyList;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;

/** Makes synthetic documents with invented contents. No document here comes from anywhere else. */
final class Samples {
    private Samples() {}

    static COSName name(String n) {
        return COSName.getPDFName(n);
    }

    /** A small document whose tags can be written right or wrong. */
    static final class Builder implements AutoCloseable {
        final PDDocument document = new PDDocument();
        final COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
        final COSDictionary root = new COSDictionary();
        final List<COSArray> pageParents = new ArrayList<>();
        final PDFont font;
        PDPage page;
        PDPageContentStream content;
        float y;

        Builder() throws IOException {
            // This font (SIL Open Font License) comes with PDFBox.
            try (InputStream in = PDDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
                font = PDType0Font.load(document, in, true);
            }
            document.setVersion(1.7f);
            newPage();
        }

        void newPage() throws IOException {
            if (content != null) content.close();
            page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            page.getCOSObject().setInt(name("StructParents"), pageParents.size());
            pageParents.add(new COSArray());
            content = new PDPageContentStream(document, page);
            y = 780;
        }

        Builder tagged() {
            catalog.setItem(name("StructTreeRoot"), root);
            root.setItem(COSName.TYPE, name("StructTreeRoot"));
            COSDictionary mark = new COSDictionary();
            mark.setBoolean(name("Marked"), true);
            catalog.setItem(name("MarkInfo"), mark);
            return this;
        }

        Builder language(String language) {
            catalog.setString(COSName.LANG, language);
            return this;
        }

        Builder title(String xmpTitle, String infoTitle, String uaPart) throws IOException {
            if (infoTitle != null) document.getDocumentInformation().setTitle(infoTitle);
            return xmp("""
                <?xpacket begin="\uFEFF" id="W5M0MpCehiHzreSzNTczkc9d"?>
                <x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about="" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:pdfuaid="http://www.aiim.org/pdfua/ns/id/">
                """ + (xmpTitle == null ? "" : "<dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">" + Reports.escape(xmpTitle) + "</rdf:li></rdf:Alt></dc:title>\n")
                + (uaPart == null ? "" : "<pdfuaid:part>" + uaPart + "</pdfuaid:part>\n")
                + "</rdf:Description></rdf:RDF></x:xmpmeta>\n<?xpacket end=\"w\"?>\n");
        }

        Builder xmp(String xml) throws IOException {
            PDMetadata metadata = new PDMetadata(document);
            metadata.importXMPMetadata(xml.getBytes(StandardCharsets.UTF_8));
            document.getDocumentCatalog().setMetadata(metadata);
            return this;
        }

        Builder showTitle() {
            COSDictionary preferences = new COSDictionary();
            preferences.setBoolean(COSName.DISPLAY_DOC_TITLE, true);
            catalog.setItem(COSName.VIEWER_PREFERENCES, preferences);
            return this;
        }

        /** An element without contents, under the root when the parent is null. */
        COSDictionary element(COSDictionary parent, String type) {
            COSDictionary e = new COSDictionary();
            e.setItem(COSName.TYPE, name("StructElem"));
            if (type != null) e.setItem(COSName.S, name(type));
            COSDictionary above = parent == null ? root : parent;
            e.setItem(COSName.P, above);
            addKid(above, e);
            return e;
        }

        static void addKid(COSDictionary parent, COSBase kid) {
            COSBase old = parent.getDictionaryObject(COSName.K);
            COSArray kids = old instanceof COSArray a ? a : new COSArray();
            if (old != null && kids != old) kids.add(old);
            parent.setItem(COSName.K, kids);
            kids.add(kid);
        }

        /** An element with one line of text that belongs to it. */
        COSDictionary text(COSDictionary parent, String type, String text, float size) throws IOException {
            COSDictionary e = element(parent, type);
            mark(e, type);
            line(text, size, 50);
            content.endMarkedContent();
            return e;
        }

        private void mark(COSDictionary e, String type) throws IOException {
            COSArray parents = pageParents.getLast();
            COSDictionary properties = new COSDictionary();
            properties.setInt(COSName.MCID, parents.size());
            content.beginMarkedContent(name(type), PDPropertyList.create(properties));
            e.setItem(name("Pg"), page);
            addKid(e, COSInteger.get(parents.size()));
            parents.add(e);
        }

        void line(String text, float size, float x) throws IOException {
            content.beginText();
            content.setFont(font, size);
            content.newLineAtOffset(x, y);
            content.showText(text);
            content.endText();
            y -= size * 1.8f;
        }

        /** A drawn picture. Without a type it is on the page but not in the tags. */
        COSDictionary picture(COSDictionary parent, String type, String alt) throws IOException {
            BufferedImage image = new BufferedImage(120, 60, BufferedImage.TYPE_INT_RGB);
            var g = image.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 120, 60);
            g.setColor(new Color(27, 107, 58));
            for (int i = 0; i < 4; i++) g.fillRect(10 + i * 28, 50 - 10 * (i + 1), 18, 10 * (i + 1));
            g.dispose();
            COSDictionary e = null;
            if (type != null) {
                e = element(parent, type);
                if (alt != null) e.setString(name("Alt"), alt);
                COSDictionary layout = new COSDictionary();
                layout.setItem(COSName.O, name("Layout"));
                layout.setItem(COSName.BBOX, new PDRectangle(50, y - 70, 160, 80).getCOSArray());
                e.setItem(COSName.A, layout);
                mark(e, type);
            }
            content.drawImage(LosslessFactory.createFromImage(document, image), 50, y - 70, 160, 80);
            if (type != null) content.endMarkedContent();
            y -= 100;
            return e;
        }

        /** Two rows and two columns. */
        COSDictionary table(COSDictionary parent, boolean headers) throws IOException {
            COSDictionary table = element(parent, "Table");
            String[][] cells = {{"Month", "Visitors"}, {"January", "120"}, {"February", "180"}};
            for (int r = 0; r < cells.length; r++) {
                COSDictionary row = element(table, "TR");
                for (String cell : cells[r]) {
                    boolean header = headers && r == 0;
                    COSDictionary c = text(row, header ? "TH" : "TD", cell, 11);
                    if (header) {
                        COSDictionary scope = new COSDictionary();
                        scope.setItem(COSName.O, name("Table"));
                        scope.setItem(name("Scope"), name("Column"));
                        c.setItem(COSName.A, scope);
                    }
                }
            }
            return table;
        }

        COSDictionary field(String fieldName, String description) {
            COSDictionary form = catalog.getCOSDictionary(COSName.ACRO_FORM);
            if (form == null) {
                form = new COSDictionary();
                form.setItem(COSName.FIELDS, new COSArray());
                catalog.setItem(COSName.ACRO_FORM, form);
            }
            COSDictionary f = new COSDictionary();
            f.setItem(COSName.TYPE, COSName.ANNOT);
            f.setItem(COSName.SUBTYPE, COSName.WIDGET);
            f.setItem(COSName.FT, COSName.TX);
            f.setString(COSName.T, fieldName);
            if (description != null) f.setString(name("TU"), description);
            f.setItem(COSName.P, page);
            f.setItem(COSName.RECT, new PDRectangle(50, 60, 200, 20).getCOSArray());
            form.getCOSArray(COSName.FIELDS).add(f);
            annotation(f);
            return f;
        }

        void annotation(COSDictionary a) {
            COSArray annotations = page.getCOSObject().getCOSArray(COSName.ANNOTS);
            if (annotations == null) {
                annotations = new COSArray();
                page.getCOSObject().setItem(COSName.ANNOTS, annotations);
            }
            annotations.add(a);
        }

        void tabOrder() {
            page.getCOSObject().setItem(name("Tabs"), COSName.S);
        }

        Path save(Path file) throws IOException {
            content.close();
            if (catalog.getDictionaryObject(name("StructTreeRoot")) != null) {
                COSArray nums = new COSArray();
                for (int i = 0; i < pageParents.size(); i++) {
                    nums.add(COSInteger.get(i));
                    nums.add(pageParents.get(i));
                }
                COSDictionary parentTree = new COSDictionary();
                parentTree.setItem(COSName.NUMS, nums);
                root.setItem(name("ParentTree"), parentTree);
            }
            Calendar at = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
            at.setTimeInMillis(1_798_617_600_000L);
            document.getDocumentInformation().setCreationDate(at);
            document.setDocumentId(1L);
            document.save(file.toFile());
            return file;
        }

        @Override
        public void close() throws IOException {
            document.close();
        }
    }

    /** Everything that the tool looks for is there. */
    static Path accessible(Path file) throws IOException {
        try (Builder b = new Builder()) {
            b.tagged().language("en-GB").title("Visitors of the example library", "Visitors of the example library", "1").showTitle();
            COSDictionary doc = b.element(null, "Document");
            b.text(doc, "H1", "Visitors of the example library", 20);
            b.text(doc, "P", "The library of this example is invented, and so are its visitors.", 11);
            b.text(doc, "H2", "Visitors by month", 15);
            b.table(doc, true);
            b.text(doc, "H2", "Growth", 15);
            b.picture(doc, "Figure", "Bar chart: the number of visitors grows every quarter.");
            b.newPage();
            b.text(doc, "H2", "Next year", 15);
            b.text(doc, "P", "The library will be open on Sundays too.", 11);
            return b.save(file);
        }
    }

    /** As many word processors make when tags are turned off. */
    static Path untagged(Path file) throws IOException {
        try (Builder b = new Builder()) {
            b.document.getDocumentInformation().setTitle("Microsoft Word - notice.docx");
            b.line("Notice to the residents", 20, 50);
            b.line("The water is cut on Monday from nine to eleven.", 11, 50);
            b.picture(null, null, null);
            return b.save(file);
        }
    }

    /** Tags that have typical mistakes, on three pages. */
    static Path faulty(Path file) throws IOException {
        try (Builder b = new Builder()) {
            b.tagged().language("english").title("Annual report", "Report 2025", null);
            COSDictionary map = new COSDictionary();
            map.setItem(name("Heading"), name("H1"));
            b.root.setItem(name("RoleMap"), map);
            COSDictionary doc = b.element(null, "Document");
            b.text(doc, "Heading", "Annual report", 20);
            b.text(doc, "H3", "Finances", 13);
            b.text(doc, "Fancy", "The numbers of this example are invented.", 11);
            b.table(doc, false);
            b.newPage();
            b.picture(doc, "Figure", null);
            b.picture(doc, "Figure", "chart2.png");
            b.picture(doc, "Figure", "Bar chart: costs fall every quarter.");
            b.newPage();
            b.text(doc, "P", "Order the report on paper:", 11);
            b.field("address", "Postal address");
            b.field("copies", null);
            return b.save(file);
        }
    }

    static COSString string(String s) {
        return new COSString(s);
    }
}
