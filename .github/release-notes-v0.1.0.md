First release of PDF Accessibility Preflight: a quick look at whether a PDF has the structure that a screen reader needs.

## What it does

- **Finds what is missing**: title, language, tags, headings, alternate texts, table headers and names of form fields.
- **Shows where**: the page and the place in the tag tree, when the file tells them.
- **Works for people and scripts**: a window for files and folders, and a command line with exit codes for CI.
- **Makes reports** as HTML and JSON.
- **Reads only, on your computer.** Nothing in a document is changed, sent or run.

## Installation

Download the package for your system, compare it with `SHA256SUMS` and unpack it. Java is included. The packages are not signed with a certificate of Microsoft or Apple, so Windows and macOS warn about them. On other systems the command line works with Java 21 or newer: `java -jar pdf-preflight-0.1.0.jar --help`.

## Good to know

- **A good result does not show that a document is accessible** or that it meets PDF/UA or WCAG. A person must review it, and every report tells what to look at.
- This is a first look and not a validator. For PDF/UA, use veraPDF as well.
