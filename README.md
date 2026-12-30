# PDF Accessibility Preflight

[![CI](https://github.com/JSP-IT/pdf-accessibility-preflight/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JSP-IT/pdf-accessibility-preflight/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/JSP-IT/pdf-accessibility-preflight)](https://github.com/JSP-IT/pdf-accessibility-preflight/releases)
[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
![Java 25](https://img.shields.io/badge/Java-25-e76f00)
![JavaFX 25](https://img.shields.io/badge/JavaFX-25-3a75b0)
![Apache PDFBox 3](https://img.shields.io/badge/Apache%20PDFBox-3-d22128)

Shows in seconds whether a PDF has the structure that a screen reader needs: a title, a language, tags, headings,
alternate texts, table headers and names of form fields. It has a window for people and a command line for scripts and CI.

Documents are only read, on your own computer. Nothing is changed, sent or run.

![The window with three example documents. One of them lacks alternate texts and names of form fields.](docs/screenshots/window.png)

> **A good result does not show that a document is accessible,** or that it meets PDF/UA or WCAG. A program can see that a
> picture has an alternate text, but not whether the text is right. [A person must review every document.](#what-a-person-must-review)

## Contents

- [Install](#install)
- [The window](#the-window)
- [The command line](#the-command-line)
- [Results](#results)
- [What is checked](#what-is-checked)
- [What is not checked](#what-is-not-checked)
- [What a person must review](#what-a-person-must-review)
- [Compared with other tools](#compared-with-other-tools)
- [Safety and limits](#safety-and-limits)
- [Documentation](#documentation)
- [Development](#development)
- [License](#license)

## Install

Version 0.1.0 is not released yet. After the release, download the package for your system from
[Releases](https://github.com/JSP-IT/pdf-accessibility-preflight/releases), compare it with `SHA256SUMS` and unpack it.
Java is included.

| System | Window | Command line |
| --- | --- | --- |
| Windows (x64) | `pdf-accessibility-preflight.exe` | `pdf-preflight.exe` |
| Linux (x64) | `bin/pdf-accessibility-preflight` | `bin/pdf-preflight` |
| macOS (Apple silicon) | `pdf-accessibility-preflight.app` | `pdf-accessibility-preflight.app/Contents/MacOS/pdf-preflight` |

The packages are not signed with a certificate of Microsoft or Apple, so Windows and macOS warn about them.

On other systems the command line works with Java 21 or newer: `java -jar pdf-preflight-0.1.0.jar --help`.

Until the release, [build it yourself](#development).

## The window

Open PDF files or a folder, or drop them on the window. The list on the left has the documents, and the right side tells
what was found in the chosen one: first what is missing, then what looks wrong, and where. **Save report** writes an HTML
or JSON report of all documents. The window works with the keyboard and follows the light or dark mode of the system.

## The command line

```sh
pdf-preflight report.pdf                                  # results in the terminal
pdf-preflight --recursive --html report.html documents/   # a folder and the folders in it, as an HTML report
pdf-preflight --format json --fail-on warning *.pdf       # for a program
```

```text
examples/untagged.pdf (1 page, PDF 1.7)
  Missing        XMP metadata: The document has no XMP metadata.
  Missing        Document language: The document does not tell its language.
  Missing        Tag tree: The document has no tags. A screen reader has to guess the structure and the reading order.
  Warning        Document title: The title looks like a file name or a default: “Microsoft Word - notice.docx”.
  …
```

`--help` lists the options. The exit code tells the result:

| Code | Meaning |
| --- | --- |
| 0 | Every document was inspected, and nothing reached the `--fail-on` level. **This does not mean that they are accessible.** |
| 1 | Something was missing, or with `--fail-on warning` also when something looked wrong |
| 2 | The command was wrong, or a report could not be written |
| 3 | Some document could not be inspected: it is damaged, needs a password or went over a limit |

For example in a CI job:

```sh
pdf-preflight --recursive --html accessibility.html --json accessibility.json build/docs || exit 1
```

Sample reports of the three [example documents](examples): [HTML](examples/reports/report.html) (download it and open it
in a browser), [JSON](examples/reports/report.json) and [text](examples/reports/report.txt).

## Results

Each check gives one of four results. None of them is called "passed", because a structure can be there and still be poor.

| Result | Meaning |
| --- | --- |
| **Found** | The structure is there, and nothing wrong was noticed in it |
| **Missing** | The structure is not there |
| **Warning** | Something is there, but it is malformed or looks wrong |
| **Not checked** | There was nothing to look at, or the tool could not tell. Neither good nor bad |

The report gives the page and the place in the tag tree, such as `Page 2, Document > Figure[2]`, when the file tells them
reliably. If it does not, the page is left out and not guessed.

## What is checked

| Subject | Checks |
| --- | --- |
| Document | Title in the XMP metadata, title shown in the window, language, metadata, encryption that forbids assistive technology |
| Tags | Marked as tagged, a tag tree that is not empty, tags with a type and the right parent, own tag names that lead to a standard type |
| Headings | Start from H1, no skipped levels, no empty headings |
| Figures | An alternate text, and not a file name or a placeholder |
| Tables | Rows and at least one header cell |
| Forms | A description in every field |
| Pages | Tab order that follows the tags, pages that have pictures but no text |

[The checks one by one](docs/checks.md) tells exactly when each result is given.

## What is not checked

The tool does not draw pages or read their contents. So it does **not** check:

- the reading order, or whether contents were left out of the tags
- colours, contrast or the size of text
- whether an alternate text, title, heading or language is *right*
- which header cell belongs to which cell in a complex table
- fonts and whether their letters can be turned into text
- links: their texts and where they lead
- XFA forms, attached files, sound, video and scripts
- conformity with PDF/UA, WCAG, EN 301 549 or any law

If a file itself says that it follows PDF/UA, the report repeats that as *not verified*.

## What a person must review

Every report ends with these questions:

1. Does the reading order make sense from beginning to end?
2. Is everything meaningful tagged, and is decoration marked as an artifact?
3. Do the tags match what they look like: headings, lists, tables, quotes?
4. Do the alternate texts tell what the figures mean here?
5. Do the title and the language match the content, also in passages of another language?
6. Is the contrast of texts and graphics high enough, and does nothing depend on colour alone?
7. Do links and form fields tell where they lead and what is asked?
8. Can the document be read and used with a keyboard and a screen reader?

## Compared with other tools

This is a quick first look, not a validator. If you must show that a document conforms to PDF/UA, use
[veraPDF](https://verapdf.org/): it tests the requirements of the standard that a machine can test, and this tool does only
a small part of that. [The comparison](docs/comparison.md) tells when to use which.

To hide personal data before sharing a document, see
[Document Privacy Studio](https://github.com/JSP-IT/document-privacy-studio). This tool does not do that.

## Safety and limits

- Documents are opened for reading only. A report is never written over a document, or over any file without `--force`.
- Scripts, actions and links in a document are never run or followed. The program does not use the network.
- Texts from a document cannot add anything to a report: they are shortened and written as plain text.
- An encrypted document that needs a password is not opened, and the tool never asks for one.

| Limit | Value |
| --- | --- |
| Size of a file | 200 MB (`--max-size`, at most 2,000) |
| Time for a document | 60 seconds (`--timeout`) |
| Pages, tags and form fields | the first 5,000 pages and 200,000 tags or fields |
| Depth of the tag tree | 200 levels |
| Documents at once | 10,000 |

What is beyond a limit is told as *Not checked*, never as *Found*. See the [security policy](SECURITY.md).

## Documentation

- [The checks one by one](docs/checks.md)
- [Reports and the JSON format](docs/report-format.md)
- [Comparison with other tools](docs/comparison.md)
- [Architecture](docs/architecture.md)
- [Security policy](SECURITY.md), [contributing](CONTRIBUTING.md), [changelog](CHANGELOG.md), [releasing](RELEASING.md)
- [Other parts and their licences](THIRD-PARTY-NOTICES.txt)

## Development

JDK 25 is needed. Gradle comes with the wrapper.

```sh
./gradlew test checkLicences     # on a server without a screen: xvfb-run -a ./gradlew test checkLicences
./gradlew packageApp             # the package for this system, into dist/
./gradlew :cli:cliJar            # the command line as one file, into cli/build/libs/
```

## License

Copyright 2026 JSP-IT Solutions. [Apache License 2.0](LICENSE). The licences of the other parts are in
[THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt).
