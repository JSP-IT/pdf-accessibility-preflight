package fi.jspit.pdfpreflight;

/** Why a document could not be inspected at all. */
public enum Problem {
    UNREADABLE("The file could not be read."),
    NOT_A_PDF("The file is not a PDF document."),
    MALFORMED("The PDF is damaged and could not be opened."),
    PASSWORD("The PDF needs a password or a certificate. This tool does not ask for them."),
    TOO_LARGE("The file is larger than the size limit."),
    TIME_LIMIT("The time limit was reached."),
    MEMORY_LIMIT("The PDF needs more memory than allowed."),
    TOO_DEEP("The PDF is nested too deeply.");

    private final String message;

    Problem(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
