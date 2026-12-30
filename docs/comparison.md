# Comparison with other tools

PDF Accessibility Preflight answers one question quickly: *does this file have the structure at all, and what is plainly
missing?* Other tools do more, and some work needs them.

| | This tool | [veraPDF](https://verapdf.org/) | [PAC](https://pac.pdf-accessibility.org/) | A person with a screen reader |
| --- | --- | --- | --- | --- |
| Purpose | First look at the structure | Validating against PDF/A and PDF/UA | Checking against PDF/UA and WCAG | Whether the document can be used |
| Extent | 15 checks | The machine-testable requirements of the standards | Many requirements of PDF/UA and WCAG, and support for the visual check | What no program can tell |
| Shows conformity | No | Only for the requirements a machine can test | Only for what it tests | Together with a validator |
| Systems | Windows, Linux, macOS | Windows, Linux, macOS | Windows | |
| Command line | Yes | Yes | Its pages do not mention one | |
| Results | In plain words, with *Not checked* told separately | By the rules of the standard | By PDF/UA and WCAG | |

The table is based on the web pages of the other tools in December 2026. See the pages for what they do now.
Commercial programs, such as Adobe Acrobat Pro, can also repair a document. This tool never changes one.

## When to use which

- **You get PDF files from many people and want to see at once which ones need work**: this tool.
- **You want a build to fail when a document loses its tags or language**: this tool, or veraPDF if the document must conform to
  PDF/UA.
- **You must show that a document conforms to PDF/UA**: veraPDF or PAC, *and* a review by a person.
- **You must meet the requirements of a law**: the same, and an expert in accessibility.

## Tried with veraPDF

The three [example documents](../examples) were validated with veraPDF against PDF/UA-1 while this version was made:

| Document | This tool | veraPDF |
| --- | --- | --- |
| `accessible-structure.pdf` | Nothing missing, no warnings | Conforms |
| `faulty-tags.pdf` | 3 missing, 7 warnings | Does not conform |
| `untagged.pdf` | 5 missing, 1 warning | Does not conform |

Three small documents made for this purpose do not show that the tools agree on others. A document can easily have nothing
missing here and still fail in veraPDF, for example because of a font.
