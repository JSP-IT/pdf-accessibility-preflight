# Changelog

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [0.1.0] - Unreleased

First version.

- 15 checks of the structure of a PDF: title, metadata, language, restrictions, tags, headings, alternate texts, table headers, names of
  form fields, tab order and pages without text.
- Four results, *Found*, *Missing*, *Warning* and *Not checked*, with the page and the place in the tag tree when the file tells
  them.
- A window for files and folders, in light and dark.
- A command line with exit codes for CI, and reports for the terminal and as HTML and JSON.
- Limits of size, time, memory and depth for damaged and hostile documents.
- Packages with their own Java for Windows, Linux and macOS, and the command line as one file for Java 21 or newer.
