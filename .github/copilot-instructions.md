# Instructions for developers and AI agents

PDF Accessibility Preflight looks at the accessibility structure of PDF documents. `cli` has the inspection, the reports and the
command line (Java 21, PDFBox, Gson), and `desktop` the window (Java 25, JavaFX).

## Build and test

```sh
./gradlew test checkLicences                    # what CI runs; without a screen under xvfb-run -a
./gradlew :desktop:appImage :cli:cliJar         # the package folder and the command line as one file
```

JDK 25 is needed. Structure and reasons: [docs/architecture.md](../docs/architecture.md).

## Lasting rules

- **Never claim conformity.** No "passed", "accessible" or "compliant" in the program or its texts. The notice and the questions for a
  person are in every report.
- **Doubt is never *Found*.** A reached limit, an unknown object or a failed read is *Not checked* or a warning.
- **Pages and places are told only when the file tells them.** Never guess.
- **Read only.** Never save a document, draw a page, run a script or action, follow a link or open an attached file.
- **No network**, updates, statistics or temporary copies of documents.
- **Every text of a document is hostile**: through `Text.clean` with a length, and escaped in HTML.
- **No recursion over the objects of a document**, and every loop over them calls `tick()` and has a limit.
- **The names of the checks and the JSON format are a promise**: see [docs/report-format.md](../docs/report-format.md).
- **The window** works with the keyboard, has names for assistive technology, and never uses colour alone.
- **Only documents made by the tests.** No documents of others, no real people or customers.
- **Do not build** redaction, privacy checks, repairs or text extraction here. Other JSP-IT tools do those.

## In the same change

Tests, a row in [docs/checks.md](../docs/checks.md) for a check, a line in [CHANGELOG.md](../CHANGELOG.md), and the examples and pictures if
they change. Commit messages are plain English sentences without `Co-authored-by` or AI attribution lines. Do not merge, tag or
release.
