package fi.jspit.pdfpreflight;

import java.util.List;

/**
 * The result of one check in one document.
 *
 * @param evidence the first places, at most {@link Limits#EVIDENCE}
 * @param evidenceTotal how many places there were in all
 */
public record Finding(String check, String title, Status status, String message, List<Evidence> evidence, int evidenceTotal) {
    public Finding {
        evidence = List.copyOf(evidence);
    }
}
