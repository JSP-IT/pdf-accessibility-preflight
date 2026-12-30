package fi.jspit.pdfpreflight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Properties;

/** Writes the results for people and for programs. Text from the documents is escaped in every format. */
public final class Reports {
    /** The number grows only when a field is removed or changes its meaning. */
    public static final String FORMAT = "pdf-accessibility-preflight/1";
    public static final String NAME = "PDF Accessibility Preflight";
    public static final String VERSION = version();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private Reports() {}

    private static String version() {
        try (InputStream in = Reports.class.getResourceAsStream("version.properties")) {
            Properties p = new Properties();
            p.load(in);
            return p.getProperty("version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The word for a document that could not be inspected, next to the words of {@link Status}. */
    private static final String NOT_INSPECTED = "Not inspected";

    // JSON

    public static String json(List<DocumentReport> documents, Instant at) {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.addProperty("tool", NAME + " " + VERSION);
        root.addProperty("createdAt", at.truncatedTo(ChronoUnit.SECONDS).toString());
        root.addProperty("notice", Checks.NOTICE);
        JsonObject summary = new JsonObject();
        summary.addProperty("documents", documents.size());
        summary.addProperty("notInspected", documents.stream().filter(d -> !d.inspected()).count());
        for (Status s : Status.values()) summary.addProperty(camel(s), documents.stream().mapToLong(d -> d.count(s)).sum());
        root.add("summary", summary);
        JsonArray list = new JsonArray();
        documents.forEach(d -> list.add(json(d)));
        root.add("documents", list);
        root.add("humanReview", GSON.toJsonTree(Checks.HUMAN_REVIEW));
        return GSON.toJson(root) + "\n";
    }

    private static JsonObject json(DocumentReport d) {
        JsonObject o = new JsonObject();
        o.addProperty("file", d.file());
        o.addProperty("inspected", d.inspected());
        if (d.problem() != null) {
            o.addProperty("problem", d.problem().name());
            o.addProperty("problemMessage", d.problem().message());
        }
        if (d.bytes() != null) o.addProperty("bytes", d.bytes());
        if (d.pages() != null) o.addProperty("pages", d.pages());
        if (d.pdfVersion() != null) o.addProperty("pdfVersion", d.pdfVersion());
        if (d.pdfUaClaim() != null) o.addProperty("unverifiedClaim", d.pdfUaClaim());
        JsonArray findings = new JsonArray();
        for (Finding f : d.findings()) {
            JsonObject x = new JsonObject();
            x.addProperty("check", f.check());
            x.addProperty("title", f.title());
            x.addProperty("status", f.status().name());
            x.addProperty("message", f.message());
            x.addProperty("evidenceTotal", f.evidenceTotal());
            x.add("evidence", GSON.toJsonTree(f.evidence()));
            findings.add(x);
        }
        o.add("findings", findings);
        return o;
    }

    private static String camel(Status s) {
        return s == Status.NOT_CHECKED ? "notChecked" : s.name().toLowerCase(java.util.Locale.ROOT);
    }

    // Terminal

    public static String terminal(List<DocumentReport> documents, int evidence) {
        StringBuilder out = new StringBuilder();
        for (DocumentReport d : documents) {
            String facts = facts(d);
            out.append(plain(d.file())).append(facts.isEmpty() ? "" : " (" + facts + ")").append('\n');
            if (!d.inspected()) out.append(line(NOT_INSPECTED, "", d.problem().message()));
            for (Finding f : d.findings()) {
                out.append(line(f.status().label(), f.title(), f.message()));
                for (Evidence e : f.evidence().subList(0, Math.min(evidence, f.evidence().size()))) out.append("                 - ").append(plain(place(e))).append('\n');
                int left = f.evidenceTotal() - Math.min(evidence, f.evidence().size());
                if (evidence > 0 && left > 0) out.append("                 - and ").append(left).append(" more\n");
            }
            out.append('\n');
        }
        out.append(summary(documents)).append('\n').append(Checks.NOTICE).append('\n');
        return out.toString();
    }

    private static String line(String status, String title, String message) {
        return String.format("  %-13s  %s%s%n", status, title.isEmpty() ? "" : title + ": ", plain(message)).replace("\r\n", "\n");
    }

    /** The names and messages are cleaned already. This keeps a mistake there from reaching the terminal. */
    private static String plain(String text) {
        return Text.clean(text, 1_000);
    }

    /** The pages, the version and what the file says about itself. */
    public static String facts(DocumentReport d) {
        StringBuilder out = new StringBuilder();
        if (d.pages() != null) out.append(", ").append(Inspection.count(d.pages(), "page", "pages"));
        if (d.pdfVersion() != null) out.append(", PDF ").append(d.pdfVersion());
        if (d.pdfUaClaim() != null) out.append(", says that it follows ").append(d.pdfUaClaim()).append(" (not verified)");
        return out.isEmpty() ? "" : out.substring(2);
    }

    /** One sentence with the numbers of all results. */
    public static String summary(List<DocumentReport> documents) {
        StringBuilder out = new StringBuilder(Inspection.count(documents.size(), "document", "documents")).append(": ");
        for (Status s : new Status[] {Status.MISSING, Status.WARNING, Status.FOUND, Status.NOT_CHECKED}) {
            long n = documents.stream().mapToLong(d -> d.count(s)).sum();
            out.append(n).append(' ').append(s.label().toLowerCase(java.util.Locale.ROOT)).append(s == Status.WARNING && n != 1 ? "s" : "").append(s == Status.NOT_CHECKED ? "" : ", ");
        }
        long failed = documents.stream().filter(d -> !d.inspected()).count();
        return out + (failed == 0 ? "." : ". " + Inspection.count((int) failed, "document", "documents") + " could not be inspected.");
    }

    public static String place(Evidence e) {
        StringBuilder out = new StringBuilder();
        if (e.page() != null) out.append("Page ").append(e.page());
        if (e.element() != null) out.append(out.isEmpty() ? "" : ", ").append(e.element());
        if (e.note() != null) out.append(out.isEmpty() ? "" : ": ").append(e.note());
        return out.toString();
    }

    // HTML

    public static String html(List<DocumentReport> documents, Instant at) {
        StringBuilder out = new StringBuilder(4096);
        out.append("""
            <!doctype html>
            <html lang="en">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
            <title>PDF accessibility preflight report</title>
            <style>
            """).append(resource("report.css")).append("</style>\n</head>\n<body>\n<main>\n<h1>PDF accessibility preflight report</h1>\n");
        out.append("<p>").append(escape(NAME + " " + VERSION)).append(", <time>").append(at.truncatedTo(ChronoUnit.SECONDS)).append("</time></p>\n");
        out.append("<p class=\"notice\">").append(escape(Checks.NOTICE)).append("</p>\n");
        out.append("<p>").append(escape(summary(documents))).append("</p>\n");
        if (documents.size() > 1) {
            out.append("<nav aria-label=\"Documents\"><ol>\n");
            for (int i = 0; i < documents.size(); i++) {
                DocumentReport d = documents.get(i);
                String result = d.inspected() ? d.count(Status.MISSING) + " missing, " + Inspection.count((int) d.count(Status.WARNING), "warning", "warnings") : "not inspected";
                out.append("<li><a href=\"#document-").append(i + 1).append("\">").append(escape(d.file())).append("</a>: ").append(result).append("</li>\n");
            }
            out.append("</ol></nav>\n");
        }
        for (int i = 0; i < documents.size(); i++) document(out, documents.get(i), i + 1);
        out.append("<section aria-labelledby=\"review\">\n<h2 id=\"review\">What a person must check</h2>\n<p>No program can answer these. They are open for every document above.</p>\n<ul>\n");
        Checks.HUMAN_REVIEW.forEach(q -> out.append("<li>").append(escape(q)).append("</li>\n"));
        return out.append("</ul>\n</section>\n</main>\n</body>\n</html>\n").toString();
    }

    private static void document(StringBuilder out, DocumentReport d, int number) {
        out.append("<section aria-labelledby=\"document-").append(number).append("\">\n<h2 id=\"document-").append(number).append("\">").append(escape(d.file())).append("</h2>\n");
        String facts = facts(d);
        if (!facts.isEmpty()) out.append("<p>").append(escape(facts)).append("</p>\n");
        if (!d.inspected()) {
            out.append("<p><strong class=\"status missing\">").append(NOT_INSPECTED).append("</strong> ").append(escape(d.problem().message())).append("</p>\n</section>\n");
            return;
        }
        out.append("<table>\n<thead><tr><th scope=\"col\">Result</th><th scope=\"col\">Check</th><th scope=\"col\">Details</th></tr></thead>\n<tbody>\n");
        for (Finding f : d.findings()) {
            out.append("<tr><td><span class=\"status ").append(f.status().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-')).append("\">").append(f.status().label())
                .append("</span></td><th scope=\"row\">").append(escape(f.title())).append("</th><td>").append(escape(f.message()));
            if (!f.evidence().isEmpty()) {
                out.append("<ul>\n");
                f.evidence().forEach(e -> out.append("<li>").append(escape(place(e))).append("</li>\n"));
                if (f.evidenceTotal() > f.evidence().size()) out.append("<li>and ").append(f.evidenceTotal() - f.evidence().size()).append(" more</li>\n");
                out.append("</ul>");
            }
            out.append("</td></tr>\n");
        }
        out.append("</tbody>\n</table>\n</section>\n");
    }

    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static String resource(String name) {
        try (InputStream in = Reports.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
