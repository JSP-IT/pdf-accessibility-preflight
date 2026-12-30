package fi.jspit.pdfpreflight;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** The documents and reports in the folder examples. */
class ExamplesTest {
    private static final Path EXAMPLES = Path.of(System.getProperty("examples"));
    private static final List<String> NAMES = List.of("accessible-structure.pdf", "faulty-tags.pdf", "untagged.pdf");

    private static List<DocumentReport> reports() throws Exception {
        Main.quietLibraries();
        java.util.ArrayList<DocumentReport> out = new java.util.ArrayList<>();
        for (String n : NAMES) out.add(new Inspector(Limits.DEFAULT).inspect(EXAMPLES.resolve(n), "examples/" + n));
        return out;
    }

    @Test
    @EnabledIfSystemProperty(named = "writeExamples", matches = "true")
    void write() throws Exception {
        Files.createDirectories(EXAMPLES.resolve("reports"));
        Samples.accessible(EXAMPLES.resolve(NAMES.get(0)));
        Samples.faulty(EXAMPLES.resolve(NAMES.get(1)));
        Samples.untagged(EXAMPLES.resolve(NAMES.get(2)));
        Instant at = Instant.parse("2026-12-30T08:00:00Z");
        Files.writeString(EXAMPLES.resolve("reports/report.html"), Reports.html(reports(), at));
        Files.writeString(EXAMPLES.resolve("reports/report.json"), Reports.json(reports(), at));
        Files.writeString(EXAMPLES.resolve("reports/report.txt"), Reports.terminal(reports(), 5));
    }

    /** Runs always, so the examples cannot tell about an older version. */
    @Test
    void theExampleReportsAreUpToDate() throws Exception {
        if (Boolean.getBoolean("writeExamples")) return;
        assertEquals(Files.readString(EXAMPLES.resolve("reports/report.txt")), Reports.terminal(reports(), 5));
        assertEquals(Files.readString(EXAMPLES.resolve("reports/report.json")), Reports.json(reports(), Instant.parse("2026-12-30T08:00:00Z")));
    }
}
