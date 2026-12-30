package fi.jspit.pdfpreflight;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {
    @TempDir Path folder;
    private Path good;
    private Path untagged;
    private String out;
    private String err;

    @BeforeEach
    void samples() throws Exception {
        good = Samples.accessible(folder.resolve("good.pdf"));
        untagged = Samples.untagged(Files.createDirectory(folder.resolve("sub")).resolve("UNTAGGED.PDF"));
    }

    private int run(Object... args) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ByteArrayOutputStream e = new ByteArrayOutputStream();
        String[] texts = java.util.Arrays.stream(args).map(Object::toString).toArray(String[]::new);
        int code = Main.run(texts, new PrintStream(o, true, StandardCharsets.UTF_8), new PrintStream(e, true, StandardCharsets.UTF_8));
        out = o.toString(StandardCharsets.UTF_8);
        err = e.toString(StandardCharsets.UTF_8);
        return code;
    }

    @Test
    void exitCodes() throws Exception {
        assertEquals(0, run(good));
        assertTrue(out.contains("1 document: 0 missing, 0 warnings, 13 found, 2 not checked."), out);
        assertEquals(1, run(untagged));
        assertEquals(0, run("--fail-on", "never", untagged));
        assertEquals(0, run("--fail-on", "warning", good));
        assertEquals(3, run("--fail-on", "never", good, folder.resolve("none.pdf")));
        assertTrue(out.contains("Not inspected"), out);
        for (Object[] wrong : new Object[][] {{}, {"--nothing", good}, {"--fail-on"}, {"--fail-on", "all", good}, {"--evidence", "51", good}, {"--timeout", "x", good}, {"--recursive"}}) {
            assertEquals(2, run(wrong));
            assertTrue(out.isEmpty() && !err.isEmpty());
        }
    }

    @Test
    void warningsCanFail() throws Exception {
        Path f = folder.resolve("w.pdf");
        try (Samples.Builder b = new Samples.Builder()) {
            b.tagged().language("fi").title("Raportti", "Raportti", null).showTitle();
            b.text(null, "H2", "Otsikko", 12);
            b.save(f);
        }
        assertEquals(0, run(f));
        assertEquals(1, run("--fail-on", "warning", f));
    }

    @Test
    void foldersAndReports() throws Exception {
        assertEquals(0, run("--format", "none", folder));
        assertEquals("", out);
        Path json = folder.resolve("r.json");
        Path html = folder.resolve("r.html");
        assertEquals(1, run("--recursive", "--json", json, "--html", html, folder));
        assertEquals(2, JsonParser.parseString(Files.readString(json)).getAsJsonObject().getAsJsonArray("documents").size());
        assertTrue(Files.readString(html).contains("href=\"#document-2\""));
        assertEquals(2, run("--json", json, good), "an existing report stays");
        assertEquals(0, run("--json", json, "--force", good));
        assertEquals(0, run("--format", "json", good));
        assertTrue(JsonParser.parseString(out).isJsonObject());
        assertEquals(2, run(Files.createDirectory(folder.resolve("empty"))));
        assertTrue(err.contains("no PDF files"));
    }

    @Test
    void aReportNeverReplacesADocument() throws Exception {
        byte[] before = Files.readAllBytes(good);
        assertEquals(2, run("--force", "--html", good, good));
        Path other = Files.copy(good, folder.resolve("document"));
        assertEquals(2, run("--force", "--json", other, other));
        assertArrayEquals(before, Files.readAllBytes(good));
        assertArrayEquals(before, Files.readAllBytes(other));
        assertEquals(2, run("--json", "x", "--html", "x", good));
    }

    @Test
    void linksOutOfAFolderAreNotFollowed() throws Exception {
        Path inside = Files.createDirectory(folder.resolve("inside"));
        try {
            Files.createSymbolicLink(inside.resolve("link.pdf"), untagged);
        } catch (UnsupportedOperationException | java.io.IOException e) {
            return; // Windows needs a permission for this.
        }
        assertEquals(2, run(inside));
    }

    @Test
    void information() throws Exception {
        assertEquals(0, run("--version"));
        assertTrue(out.matches("PDF Accessibility Preflight \\d+\\.\\d+\\.\\d+\\R"), out);
        assertEquals(0, run("--help"));
        assertEquals(0, run("--checks"));
        assertTrue(Checks.ALL.stream().allMatch(c -> out.contains(c.id())));
        // A name that begins with two dashes.
        assertEquals(3, run("--", "--version"));
    }
}
