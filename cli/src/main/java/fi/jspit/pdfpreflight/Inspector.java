package fi.jspit.pdfpreflight;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessReadBufferedFile;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/**
 * Opens a document for reading only and runs the checks. Scripts, actions and links in the document are never run or
 * followed, pages are not drawn, and nothing is written.
 */
public final class Inspector {
    /** Damaged or hostile files can be nested deeply, and the parser calls itself for each level. */
    private static final long STACK = 16L * 1024 * 1024;

    private final Limits limits;

    public Inspector(Limits limits) {
        this.limits = limits;
    }

    /** Never throws because of the document: every trouble becomes a {@link Problem} in the report. */
    public DocumentReport inspect(Path path, String displayName) throws InterruptedException {
        String name = Text.clean(displayName, 500);
        Long size = null;
        try {
            if (!Files.isRegularFile(path)) return DocumentReport.failed(name, null, Problem.UNREADABLE);
            size = Files.size(path);
            if (size > limits.bytes()) return DocumentReport.failed(name, size, Problem.TOO_LARGE);
            if (!startsLikePdf(path)) return DocumentReport.failed(name, size, Problem.NOT_A_PDF);
        } catch (IOException e) {
            return DocumentReport.failed(name, size, Problem.UNREADABLE);
        }
        long bytes = size;
        AtomicReference<DocumentReport> result = new AtomicReference<>();
        Thread worker = new Thread(null, () -> result.set(guarded(path, name, bytes)), "inspect", STACK);
        worker.setDaemon(true);
        worker.start();
        try {
            worker.join(limits.time());
        } finally {
            // Also closes the file, because its channel is interruptible, so a slow parser ends too.
            if (worker.isAlive()) worker.interrupt();
        }
        DocumentReport report = result.get();
        return report != null ? report : DocumentReport.failed(name, bytes, Problem.TIME_LIMIT);
    }

    private DocumentReport guarded(Path path, String name, long bytes) {
        try {
            return open(path, name, bytes);
        } catch (InvalidPasswordException | LinkageError e) {
            // Certificate encryption would need a library that is left out on purpose.
            return DocumentReport.failed(name, bytes, Problem.PASSWORD);
        } catch (StackOverflowError e) {
            return DocumentReport.failed(name, bytes, Problem.TOO_DEEP);
        } catch (OutOfMemoryError e) {
            return DocumentReport.failed(name, bytes, Problem.MEMORY_LIMIT);
        } catch (Inspection.OutOfTime e) {
            return DocumentReport.failed(name, bytes, Problem.TIME_LIMIT);
        } catch (IOException | RuntimeException e) {
            return DocumentReport.failed(name, bytes, Thread.currentThread().isInterrupted() ? Problem.TIME_LIMIT : Problem.MALFORMED);
        }
    }

    private DocumentReport open(Path path, String name, long bytes) throws IOException {
        long deadline = System.nanoTime() + limits.time().toNanos();
        try (RandomAccessReadBufferedFile file = new RandomAccessReadBufferedFile(path);
             PDDocument document = Loader.loadPDF(file, "", null, null, IOUtils.createMemoryOnlyStreamCache())) {
            return new Inspection(document, limits, deadline).report(name, bytes);
        }
    }

    /** The header can have some other bytes before it, as in the viewers. */
    private static boolean startsLikePdf(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            return new String(in.readNBytes(1024), StandardCharsets.ISO_8859_1).contains("%PDF-");
        }
    }
}
