# Reports and the JSON format

All reports have the same results: the documents in the order they were given, the results of each, and what a person must
review.

- **Terminal**: plain text without colours, so that it also works in a log. `--evidence` sets how many places are listed.
- **HTML**: one file without scripts, outside addresses or other files. It can be sent and printed as it is.
- **JSON**: for programs. The format is below.

**The reports have texts from the documents**, such as titles, names of fields and poor alternate texts, and the file names
as you gave them. Think about who gets the report if the documents are confidential.

## JSON

`format` is `pdf-accessibility-preflight/1`. New fields can be added to version 1, so ignore those you do not know. If a
field is removed or its meaning changes, the number changes.

| Field | Meaning |
| --- | --- |
| `format`, `tool`, `createdAt` | The version of the format, the version of the tool and the time (UTC) |
| `notice` | What the results do not show. Show it with the results |
| `summary` | The numbers of documents, of documents that were not inspected, and of each result |
| `documents[]` | One for each file |
| `humanReview[]` | What a person must review in every document |

A document:

| Field | Meaning |
| --- | --- |
| `file`, `bytes` | The name as it was given, and the size |
| `inspected` | `false` when the document could not be inspected. Then `problem` and `message` tell why, and there are no findings |
| `pages`, `pdfVersion` | Left out when not known |
| `unverifiedClaim` | What the file says about itself, such as `PDF/UA-1`. The tool does not verify it |
| `findings[]` | One for each check |

A finding:

| Field | Meaning |
| --- | --- |
| `check` | [The name of the check](checks.md). It does not change |
| `status` | `FOUND`, `MISSING`, `WARNING` or `NOT_CHECKED` |
| `title`, `message` | For people. The words can change between versions |
| `evidenceTotal`, `evidence[]` | The number of places, and the first 50 of them |
| `evidence[].page` | Counted from 1. Left out when the file does not tell it reliably |
| `evidence[].element` | The place in the tag tree, or the name of a form field |
| `evidence[].note` | What was seen there |

The reasons in `problem`: `UNREADABLE`, `NOT_A_PDF`, `MALFORMED`, `PASSWORD`, `TOO_LARGE`, `TIME_LIMIT`, `MEMORY_LIMIT`,
`TOO_DEEP`.

A [sample](../examples/reports/report.json) is in the repository.
