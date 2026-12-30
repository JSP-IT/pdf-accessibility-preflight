package fi.jspit.pdfpreflight;

import java.util.List;

/**
 * Everything that is told about one document.
 *
 * @param file the name as the user gave it
 * @param problem null when the document was inspected
 * @param pdfUaClaim what the file says about itself, such as {@code PDF/UA-1}, or null. The tool does not verify it.
 */
public record DocumentReport(String file, Long bytes, Integer pages, String pdfVersion, String pdfUaClaim, Problem problem, List<Finding> findings) {
    public DocumentReport {
        findings = List.copyOf(findings);
    }

    static DocumentReport failed(String file, Long bytes, Problem problem) {
        return new DocumentReport(file, bytes, null, null, null, problem, List.of());
    }

    public boolean inspected() {
        return problem == null;
    }

    public long count(Status status) {
        return findings.stream().filter(f -> f.status() == status).count();
    }
}
