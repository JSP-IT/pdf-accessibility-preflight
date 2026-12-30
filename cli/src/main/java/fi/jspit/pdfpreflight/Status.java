package fi.jspit.pdfpreflight;

/** The result of one check. There is no "passed": a found structure can still be a poor one. */
public enum Status {
    /** The structure is there, and nothing wrong was noticed in it. */
    FOUND("Found"),
    /** The structure is not there. */
    MISSING("Missing"),
    /** Something is there, but it is malformed or looks wrong. */
    WARNING("Warning"),
    /** The tool could not tell, or there was nothing to look at. Never a good or a bad result. */
    NOT_CHECKED("Not checked");

    private final String label;

    Status(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
