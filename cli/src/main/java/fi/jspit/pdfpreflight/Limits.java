package fi.jspit.pdfpreflight;

import java.time.Duration;

/**
 * How much of a document is looked at. What is beyond a limit is told as not checked, never as found.
 *
 * @param bytes the largest file that is opened
 * @param pages how many pages are looked at
 * @param elements how many elements of the tag tree, and how many form fields, are looked at
 * @param depth how deep in the tag tree is looked
 * @param time the time for one document
 */
public record Limits(long bytes, int pages, int elements, int depth, Duration time) {
    public static final Limits DEFAULT = new Limits(200L * 1024 * 1024, 5_000, 200_000, 200, Duration.ofSeconds(60));

    /** How many places are listed in one finding. */
    public static final int EVIDENCE = 50;
}
