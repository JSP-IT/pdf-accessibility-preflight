# Architecture

```text
cli/      the inspection, the reports and the command line   Java 21 or newer, Apache PDFBox, Gson
desktop/  the window                                          Java 25, JavaFX
```

The window uses the same inspection and reports as the command line, so both always give the same results.

## From a file to a report

1. `Inspector` looks at the size and the beginning of the file and opens it with PDFBox for reading only, in a thread of its
   own with a time limit. Whatever goes wrong becomes a `Problem` in the report, never an exception.
2. `Inspection` reads the pages, metadata, settings and form fields. `TagTree` walks through the tags once.
3. The results are `Finding`s with a `Status` and the places as `Evidence`, in a `DocumentReport`.
4. `Reports` writes them for the terminal, as HTML and as JSON.

## Decisions

- **The plain objects of the file are used**, and not PDFBox's classes for tags and forms. Those expect a file that follows the
  rules, and this tool is for files that do not.
- **Nothing calls itself in the tag tree.** A hostile file can be nested as deep as it likes. The walk has its own stack, and
  objects that were seen already are not entered again.
- **The time limit really ends the work**: the walks look at the clock, and closing the file stops PDFBox too.
- **Memory**: streams are kept in memory and never in temporary files, because documents can be confidential. The packages give
  the program 1 GB, and a document that needs more is told as not inspected.
- **Pages are not drawn and their contents are not read.** This keeps the tool fast and leaves out the largest part of the code
  where faults of PDF programs have been. The price is in [what is not checked](../README.md#what-is-not-checked).
- **Bouncy Castle is left out.** PDFBox needs it only for documents encrypted with a certificate, and those need a key anyway.
- **No JavaFX WebView** and no FXML. The window has only ordinary controls, and texts from documents are only texts.

## Packages

`jpackage` makes a package with its own Java on the system it is for: `./gradlew packageApp`. The same package has the window and
the command line. `:cli:cliJar` makes one file of the command line for any system with Java 21 or newer.
