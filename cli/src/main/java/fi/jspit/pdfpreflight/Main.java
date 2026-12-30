package fi.jspit.pdfpreflight;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** The command line. Exit codes are a promise to scripts: see {@link #USAGE}. */
public final class Main {
    static final int OK = 0;
    static final int FINDINGS = 1;
    static final int USAGE_ERROR = 2;
    static final int NOT_INSPECTED = 3;
    private static final int MAX_FILES = 10_000;

    static final String USAGE = """
        Looks at the accessibility structure of PDF documents. Reads them only, on this computer.

        Usage: pdf-preflight [options] <file or folder>...

          --recursive            also the folders inside the given folders
          --fail-on LEVEL        missing (default), warning or never: when the exit code is 1
          --html FILE            write an HTML report
          --json FILE            write a JSON report
          --format FORMAT        what goes to the standard output: terminal (default), json, html or none
          --evidence N           places listed for each result in the terminal, 0-50 (default 5)
          --force                write over an existing report
          --max-size MB          largest file to open, 1-2000 (default 200)
          --timeout SECONDS      time for one document, 1-3600 (default 60)
          --checks               list the checks
          --version              tell the version
          --help                 show this help

        Exit codes:
          0  every document was inspected, and nothing reached the --fail-on level
          1  something was missing (or, with --fail-on warning, looked wrong)
          2  the command was wrong or a report could not be written
          3  some document could not be inspected

        Exit code 0 does not mean that a document is accessible. A person must review it.
        """;

    private static final class Options {
        final List<String> targets = new ArrayList<>();
        boolean recursive;
        boolean force;
        String failOn = "missing";
        String format = "terminal";
        Path html;
        Path json;
        int evidence = 5;
        long maxSize = 200;
        long timeout = 60;
    }

    private static final class Wrong extends Exception {
        Wrong(String message) {
            super(message);
        }
    }

    /** A document and the name it gets in the report. */
    private record Target(Path path, String name) {}

    private Main() {}

    public static void main(String[] args) throws InterruptedException {
        PrintStream out = new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), false, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8);
        int code = run(args, out, err);
        out.flush();
        // A document that reached its time limit can have a thread left.
        System.exit(code);
    }

    /** PDFBox tells about every oddity of a damaged file. The report has what matters. */
    public static void quietLibraries() {
        Logger.getLogger("org.apache").setLevel(Level.OFF);
    }

    static int run(String[] args, PrintStream out, PrintStream err) throws InterruptedException {
        quietLibraries();
        List<String> all = Arrays.asList(args);
        // After "--" there are only names.
        List<String> given = all.contains("--") ? all.subList(0, all.indexOf("--")) : all;
        if (all.isEmpty() || given.contains("--help") || given.contains("-h")) {
            (all.isEmpty() ? err : out).print(USAGE);
            return all.isEmpty() ? USAGE_ERROR : OK;
        }
        if (given.contains("--version")) {
            out.println(Reports.NAME + " " + Reports.VERSION);
            return OK;
        }
        if (given.contains("--checks")) {
            Checks.ALL.forEach(c -> out.println(c.id() + "\n    " + c.explanation()));
            out.println("\nWhat a person must check:");
            Checks.HUMAN_REVIEW.forEach(q -> out.println("  - " + q));
            return OK;
        }
        try {
            Options o = parse(all);
            List<Target> targets = targets(o);
            checkOutput(o.html, o, targets);
            checkOutput(o.json, o, targets);
            Inspector inspector = new Inspector(new Limits(o.maxSize * 1024 * 1024, Limits.DEFAULT.pages(), Limits.DEFAULT.elements(), Limits.DEFAULT.depth(), Duration.ofSeconds(o.timeout)));
            List<DocumentReport> reports = new ArrayList<>();
            for (Target t : targets) reports.add(inspector.inspect(t.path, t.name));
            Instant now = Instant.now();
            write(o.html, o, () -> Reports.html(reports, now));
            write(o.json, o, () -> Reports.json(reports, now));
            switch (o.format) {
                case "json" -> out.print(Reports.json(reports, now));
                case "html" -> out.print(Reports.html(reports, now));
                case "terminal" -> out.print(Reports.terminal(reports, o.evidence));
                default -> { }
            }
            return exitCode(reports, o.failOn);
        } catch (Wrong e) {
            err.println("pdf-preflight: " + Text.clean(e.getMessage(), 1_000));
            err.println("Try --help.");
            return USAGE_ERROR;
        }
    }

    static int exitCode(List<DocumentReport> reports, String failOn) {
        if (reports.stream().anyMatch(r -> !r.inspected())) return NOT_INSPECTED;
        long found = switch (failOn) {
            case "missing" -> reports.stream().mapToLong(r -> r.count(Status.MISSING)).sum();
            case "warning" -> reports.stream().mapToLong(r -> r.count(Status.MISSING) + r.count(Status.WARNING)).sum();
            default -> 0;
        };
        return found > 0 ? FINDINGS : OK;
    }

    private static Options parse(List<String> args) throws Wrong {
        Options o = new Options();
        boolean onlyNames = false;
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (onlyNames || !a.startsWith("--")) {
                o.targets.add(a);
                continue;
            }
            switch (a) {
                case "--" -> onlyNames = true;
                case "--recursive" -> o.recursive = true;
                case "--force" -> o.force = true;
                case "--fail-on" -> o.failOn = choice(a, value(args, ++i, a), "missing", "warning", "never");
                case "--format" -> o.format = choice(a, value(args, ++i, a), "terminal", "json", "html", "none");
                case "--html" -> o.html = path(value(args, ++i, a));
                case "--json" -> o.json = path(value(args, ++i, a));
                case "--evidence" -> o.evidence = (int) number(a, value(args, ++i, a), 0, Limits.EVIDENCE);
                case "--max-size" -> o.maxSize = number(a, value(args, ++i, a), 1, 2_000);
                case "--timeout" -> o.timeout = number(a, value(args, ++i, a), 1, 3_600);
                default -> throw new Wrong("unknown option " + a);
            }
        }
        if (o.targets.isEmpty()) throw new Wrong("give at least one file or folder");
        return o;
    }

    private static String value(List<String> args, int i, String option) throws Wrong {
        if (i >= args.size()) throw new Wrong(option + " needs a value");
        return args.get(i);
    }

    private static String choice(String option, String value, String... allowed) throws Wrong {
        if (!Arrays.asList(allowed).contains(value)) throw new Wrong(option + " can be " + String.join(", ", allowed));
        return value;
    }

    private static long number(String option, String value, long min, long max) throws Wrong {
        try {
            long n = Long.parseLong(value);
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException e) {
            // The same message as for a number outside the limits.
        }
        throw new Wrong(option + " must be a number between " + min + " and " + max);
    }

    private static Path path(String text) throws Wrong {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            throw new Wrong("not a file name: " + text);
        }
    }

    private static List<Target> targets(Options o) throws Wrong {
        List<Target> out = new ArrayList<>();
        for (String text : o.targets) {
            Path p = path(text);
            if (!Files.isDirectory(p)) {
                out.add(new Target(p, text));
                continue;
            }
            // Links are not followed, so a folder cannot lead out of itself or around in circles.
            try (Stream<Path> files = Files.walk(p, o.recursive ? 50 : 1)) {
                files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf") && Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS))
                    .sorted().limit(MAX_FILES + 1L).forEach(f -> out.add(new Target(f, f.toString())));
            } catch (IOException | UncheckedIOException e) {
                throw new Wrong("cannot read the folder " + text);
            }
        }
        if (out.isEmpty()) throw new Wrong("no PDF files were found");
        if (out.size() > MAX_FILES) throw new Wrong("more than " + MAX_FILES + " files at once");
        return out;
    }

    /** Before anything is inspected, so that a long run does not end in a wrong file name. */
    private static void checkOutput(Path file, Options o, List<Target> targets) throws Wrong {
        if (file == null) return;
        if (file.toString().toLowerCase(Locale.ROOT).endsWith(".pdf")) throw new Wrong("a report cannot be written to a .pdf file: " + file);
        if (o.html != null && o.html.equals(o.json)) throw new Wrong("the two reports need different files");
        if (!Files.exists(file)) return;
        if (Files.isDirectory(file)) throw new Wrong("this is a folder: " + file);
        if (!o.force) throw new Wrong("the file exists already, use --force to write over it: " + file);
        for (Target t : targets) {
            try {
                if (Files.exists(t.path) && Files.isSameFile(t.path, file)) throw new Wrong("a report cannot replace an inspected document: " + file);
            } catch (IOException e) {
                throw new Wrong("cannot read " + t.path);
            }
        }
    }

    private static void write(Path file, Options o, java.util.function.Supplier<String> content) throws Wrong {
        if (file == null) return;
        try {
            if (o.force) Files.writeString(file, content.get());
            else Files.writeString(file, content.get(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (FileAlreadyExistsException e) {
            throw new Wrong("the file exists already, use --force to write over it: " + file);
        } catch (IOException e) {
            throw new Wrong("cannot write " + file);
        }
    }
}
