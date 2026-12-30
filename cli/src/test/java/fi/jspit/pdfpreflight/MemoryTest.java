package fi.jspit.pdfpreflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.DeflaterOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Hostile files in a Java of its own with little memory. The files after them must still be inspected. */
class MemoryTest {
    @TempDir Path folder;

    private static byte[] zeros(int megabytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStream deflate = new DeflaterOutputStream(out)) {
            byte[] block = new byte[1024 * 1024];
            java.util.Arrays.fill(block, (byte) ' ');
            for (int i = 0; i < megabytes; i++) deflate.write(block);
        }
        return out.toByteArray();
    }

    /** A valid small PDF whose metadata grows a thousandfold when it is opened. */
    private Path bomb() throws IOException {
        byte[] zeros = zeros(700);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("%PDF-1.7\n1 0 obj\n<</Type/Catalog/Pages 2 0 R/Metadata 4 0 R>>\nendobj\n2 0 obj\n<</Type/Pages/Kids[3 0 R]/Count 1>>\nendobj\n3 0 obj\n<</Type/Page/Parent 2 0 R/MediaBox[0 0 10 10]>>\nendobj\n".getBytes(StandardCharsets.ISO_8859_1));
        out.write(("4 0 obj\n<</Type/Metadata/Subtype/XML/Filter/FlateDecode/Length " + zeros.length + ">>\nstream\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write(zeros);
        out.write("\nendstream\nendobj\ntrailer\n<</Root 1 0 R/Size 5>>\nstartxref\n0\n%%EOF\n".getBytes(StandardCharsets.ISO_8859_1));
        return Files.write(folder.resolve("a-bomb.pdf"), out.toByteArray());
    }

    /** Arrays inside arrays, which a parser reads by calling itself. */
    private Path deep() throws IOException {
        int depth = 2_000_000;
        return Files.writeString(folder.resolve("b-deep.pdf"), "%PDF-1.7\n1 0 obj\n<</Type/Catalog/Pages 2 0 R/K " + "[".repeat(depth) + "]".repeat(depth)
            + ">>\nendobj\n2 0 obj\n<</Type/Pages/Kids[]/Count 0>>\nendobj\ntrailer\n<</Root 1 0 R/Size 3>>\nstartxref\n0\n%%EOF\n", StandardCharsets.ISO_8859_1);
    }

    @Test
    void aHostileFileDoesNotStopTheOthers() throws Exception {
        bomb();
        deep();
        Samples.accessible(folder.resolve("c-good.pdf"));
        Path json = folder.resolve("out.json");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx160m", "-cp", System.getProperty("java.class.path"),
            "fi.jspit.pdfpreflight.Main", "--timeout", "40", "--format", "terminal", "--json", json.toString(), folder.toString()).redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(90, TimeUnit.SECONDS));
        assertEquals(Main.NOT_INSPECTED, p.exitValue(), output);
        assertTrue(!output.contains("Exception") && !output.contains("Error"), output);
        var documents = com.google.gson.JsonParser.parseString(Files.readString(json)).getAsJsonObject().getAsJsonArray("documents");
        List<String> problems = documents.asList().stream().map(d -> d.getAsJsonObject().has("problem") ? d.getAsJsonObject().get("problem").getAsString() : "ok").toList();
        assertEquals("ok", problems.get(2), output);
        assertTrue(List.of("MEMORY_LIMIT").contains(problems.get(0)), problems.toString());
        assertTrue(List.of("TOO_DEEP", "MEMORY_LIMIT", "MALFORMED").contains(problems.get(1)), problems.toString());
    }
}
