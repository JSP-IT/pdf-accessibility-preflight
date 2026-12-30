package fi.jspit.pdfpreflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.StringReader;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.apache.pdfbox.cos.COSDictionary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class ReportsTest {
    /** Text that would do something in a web page, a terminal, or a line of its own. */
    private static final String HOSTILE = "</title><script>alert(1)</script><img src=x onerror='alert(2)'>\"&\u001b]0;owned\u0007\u001b[31m\r\n  Found          Fake: line\u202Egpj.exe\u0000";

    @TempDir Path folder;

    private DocumentReport hostile() throws Exception {
        Main.quietLibraries();
        try (Samples.Builder b = new Samples.Builder()) {
            b.tagged().title(HOSTILE.replaceAll("[\\x00\\x1b\\x07]", ""), HOSTILE, "1&lt;b>x").language(HOSTILE);
            COSDictionary doc = b.element(null, "Document<script>");
            b.element(doc, "Figure").setString(Samples.name("Alt"), "<svg onload=alert(3)>.png");
            b.field(HOSTILE, null);
            Path file = b.save(folder.resolve("hostile.pdf"));
            return new Inspector(Limits.DEFAULT).inspect(file, HOSTILE + ".pdf");
        }
    }

    private static org.w3c.dom.Document parse(String html) throws Exception {
        // The report is also well-formed XML, except for the head's empty elements.
        String xml = html.replaceFirst("<!doctype html>", "").replaceAll("<meta ([^>]*)>", "<meta $1/>");
        return DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    @Test
    void htmlHasNothingFromTheDocumentAsMarkup() throws Exception {
        String html = Reports.html(List.of(hostile()), Instant.EPOCH);
        var dom = parse(html);
        for (String tag : List.of("script", "img", "svg", "b", "iframe", "link", "object", "form")) assertEquals(0, dom.getElementsByTagName(tag).getLength(), tag);
        var all = dom.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            var attributes = all.item(i).getAttributes();
            for (int j = 0; j < attributes.getLength(); j++) assertFalse(attributes.item(j).getNodeName().startsWith("on"));
        }
        assertTrue(html.contains("default-src 'none'"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertEquals("en", ((Element) dom.getElementsByTagName("html").item(0)).getAttribute("lang"));
        assertFalse(html.contains("\u202E") || html.contains("\u001b") || html.contains("\u0000"));
    }

    @Test
    void terminalStaysOnItsOwnLines() throws Exception {
        String text = Reports.terminal(List.of(hostile()), 50);
        assertTrue(text.chars().allMatch(c -> c == '\n' || !Character.isISOControl(c)));
        assertFalse(text.contains("\u202E"));
        assertTrue(text.lines().noneMatch(l -> l.startsWith("  Found          Fake")));
        assertTrue(text.contains(Checks.NOTICE));
    }

    @Test
    void jsonIsCompleteAndSafe() throws Exception {
        DocumentReport r = hostile();
        JsonObject o = JsonParser.parseString(Reports.json(List.of(r, DocumentReport.failed("x.pdf", 5L, Problem.PASSWORD)), Instant.EPOCH)).getAsJsonObject();
        assertEquals("pdf-accessibility-preflight/1", o.get("format").getAsString());
        assertEquals("1970-01-01T00:00:00Z", o.get("createdAt").getAsString());
        assertEquals(1, o.getAsJsonObject("summary").get("notInspected").getAsInt());
        assertEquals(Checks.HUMAN_REVIEW.size(), o.getAsJsonArray("humanReview").size());
        JsonObject first = o.getAsJsonArray("documents").get(0).getAsJsonObject();
        assertEquals(Checks.ALL.size(), first.getAsJsonArray("findings").size());
        assertEquals("PDF/UA-1<b>x", first.get("unverifiedClaim").getAsString());
        assertEquals("PASSWORD", o.getAsJsonArray("documents").get(1).getAsJsonObject().get("problem").getAsString());
        assertFalse(Reports.json(List.of(r), Instant.EPOCH).contains("<script>"));
    }

    /** The words that would promise too much. */
    @Test
    void noReportSaysThatADocumentIsAccessible() throws Exception {
        Main.quietLibraries();
        DocumentReport good = new Inspector(Limits.DEFAULT).inspect(Samples.accessible(folder.resolve("good.pdf")), "good.pdf");
        for (String text : List.of(Reports.terminal(List.of(good), 5), Reports.html(List.of(good), Instant.EPOCH), Reports.json(List.of(good), Instant.EPOCH))) {
            assertTrue(text.contains("does not show that a document is accessible"));
            assertFalse(text.matches("(?is).*\\b(passed|compliant|conforms|is valid|success)\\b.*"));
        }
        assertTrue(Reports.terminal(List.of(good), 5).contains("says that it follows PDF/UA-1 (not verified)"));
        assertTrue(Reports.html(List.of(good), Instant.EPOCH).contains("What a person must check"));
    }

    @Test
    void cleaning() {
        assertEquals("a b", Text.clean("a\nb"));
        assertEquals("a\uFFFDb", Text.clean("a\u001bb"));
        assertEquals("ab…", Text.clean("abc", 2));
        assertEquals("😀…", Text.clean("😀😀", 1));
        assertTrue(Text.blank("\u00a0\u200b \n"));
        assertFalse(Text.blank("a"));
    }
}
