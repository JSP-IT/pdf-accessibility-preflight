package fi.jspit.pdfpreflight;

/**
 * Where something was seen.
 *
 * @param page the page number counted from 1, or null when the file does not tell it reliably
 * @param element the place in the tag tree, such as {@code Document > Sect[2] > Figure[1]}, or a field's name, or null
 * @param note what was seen there, or null
 */
public record Evidence(Integer page, String element, String note) {
    static Evidence page(int page) {
        return new Evidence(page, null, null);
    }

    static Evidence note(String note) {
        return new Evidence(null, null, note);
    }
}
