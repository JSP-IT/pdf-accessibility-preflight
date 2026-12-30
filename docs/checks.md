# The checks one by one

Each check looks only at the structure of the file. `pdf-preflight --checks` prints the list. The names in the first
column are in the JSON report and do not change.

## Document

| Check | Found | Warning | Missing |
| --- | --- | --- | --- |
| `metadata.title` | A title in the XMP metadata (`dc:title`) | The title is only in the old document information, the two differ, or it looks like a file name or a default such as "Untitled" | No title |
| `metadata.xmp` | XMP metadata that can be read | The metadata is malformed | No XMP metadata |
| `viewer.show-title` | `DisplayDocTitle` is true | | It is false or not there |
| `document.language` | `Lang` has the form of a language code. The tool does not know whether the language exists or matches the text | Something else, such as "english" | No language |
| `security.restrictions` | Not encrypted, or reading for accessibility is allowed | The file forbids reading its text, also for assistive technology | |

## Tags

| Check | Found | Warning | Missing |
| --- | --- | --- | --- |
| `tags.marked` | `MarkInfo` says that the file is tagged | It also says that some tags may be wrong (`Suspects`) | It does not say so |
| `tags.tree` | The tag tree has elements | Its place has something else, or only broken references | No tag tree, or an empty one |
| `tags.well-formed` | Every tag has a type and names the right parent, and none is in two places or inside itself | Otherwise, or a language of a tag does not have the form of a language code | |
| `tags.roles` | Every type is a standard type of PDF 1.7 or 2.0, MathML, or leads to one through the role map | A type does not lead to a standard type, or the map goes in circles. Each name is told once | |

## Contents of the tags

| Check | Found | Warning | Missing |
| --- | --- | --- | --- |
| `headings.structure` | The first heading is H1 and no level is skipped downwards | A level is skipped, a heading is empty, H and numbered headings are mixed, or there are no headings at all | |
| `figures.alternate-text` | Every `Figure` and `Formula` has `Alt` or `ActualText`, or is inside an element that has | A text looks like a file name or a placeholder such as "image 1", or there are pictures but no `Figure` tags | A figure has neither |
| `tables.headers` | Every `Table` has rows and at least one `TH` | A table lacks rows or header cells | |

Without tags these three, `tags.well-formed` and `tags.roles` are *Not checked*.

## Forms and pages

| Check | Found | Warning | Missing |
| --- | --- | --- | --- |
| `forms.names` | Every field has a description (`TU`), also one that comes from its parent | | A field has none |
| `pages.tab-order` | Every page with annotations has `Tabs` = `S` | A page with annotations does not | |
| `pages.text` | No page has pictures without fonts | A page has pictures but no fonts, so it is probably a scan | |

Without fields or annotations the first two are *Not checked*. An XFA form is never checked, and the result says so.
`pages.text` looks at the resources of the page and not at its contents. A scan with a hidden text layer has fonts and is
*Found*, whatever the quality of its text.

## Not checked

This result is given when there was nothing to look at, when the check needs something that is missing, or when a
[limit](../README.md#safety-and-limits) was reached and nothing wrong was seen before it. If something wrong was seen
before the limit, the result is a warning or missing, and the message tells that only a part was looked at.

## Documents that could not be inspected

A document gets no results at all when the file cannot be read, is not a PDF, is damaged beyond opening, needs a password
or a certificate, is larger than the size limit, or goes over the limit of time, memory or depth. The report tells the
reason, the exit code is 3, and the other documents are still inspected. PDFBox repairs many damaged files while reading.
Then the results are about the repaired structure, and a viewer can see the file differently.

## Pages and places

The page of a tag comes from the tag itself, from its first contents, or from the tags above it. If none of them tells it, the
page is left out. At most 50 places are listed for each result, and the report tells how many there were in all.
