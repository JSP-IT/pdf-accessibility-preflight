# Security policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems. Report them privately through GitHub's
[private vulnerability reporting](https://github.com/JSP-IT/pdf-accessibility-preflight/security/advisories/new) for this
repository. Tell the version, your system and how to see the problem. Attach a document only if it is made for the purpose: never
send a confidential one.

We aim to answer within 5 business days and will agree on a fix and disclosure timeline with you.

## Supported versions

The latest release gets fixes. 0.1.0 is not released yet.

## Of particular interest

- A document that is changed, or a report that replaces a file without permission
- Any network use, or a script, action or link of a document that is run or followed
- Text of a document that becomes code in an HTML report, or that sends control characters to the terminal
- A document that gets past the limits of time, memory or depth, or stops the inspection of the others
- A limit or an error that is told as *Found*

## How the tool is limited on purpose

- Documents are opened for reading only. Reports cannot have a name that ends in `.pdf`, cannot replace an inspected document, and
  replace another file only with `--force` or after the question of the save window.
- PDFBox is used only to read the objects of the file. Pages are not drawn, JavaScript is not run and attached files are not opened.
- The program has no code that uses the network, no updates of its own and no statistics.
- The HTML report has no scripts and forbids them with a content security policy. All texts are escaped.
- Links to files and folders inside a given folder are not followed.

## Known limitations

- A flaw in Java, PDFBox or JavaFX is also a flaw of this tool. The packages have their own Java, so get a new version when one is
  released.
- The packages are not signed with a certificate of Microsoft or Apple. Compare the file with `SHA256SUMS` of the release.
- Reports have texts from the documents. See [the report format](docs/report-format.md).
