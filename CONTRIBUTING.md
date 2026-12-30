# Contributing

Bug reports, documentation and code are welcome.

## Reporting issues

Tell the version, your system, what you did, what you expected and what happened. If a document gives a wrong result, describe its
structure or attach a small document made for the purpose. **Never attach a confidential document.** Security problems go to the
private channel in [SECURITY.md](SECURITY.md).

## Development

JDK 25 is needed. Gradle comes with the wrapper.

```sh
./gradlew test checkLicences        # before a pull request; without a screen: xvfb-run -a ./gradlew …
./gradlew :desktop:appImage         # the package folder for this system, into desktop/build/package/image
```

The example documents and reports are made by the tests:

```sh
./gradlew :cli:test -PwriteExamples --tests "*ExamplesTest*"
./gradlew :desktop:test -Pscreenshots
```

The second one draws the pictures in `docs/screenshots`. Look at every changed picture.

## Rules

The lasting rules are in [.github/copilot-instructions.md](.github/copilot-instructions.md). The most important:

- **Doubt is never *Found*.** What was not looked at is *Not checked*, and nothing is ever called passed, accessible or compliant.
- **Documents are never changed, sent or run**, and pages are not drawn.
- **Tests use only documents that they make themselves.** Do not add documents of others.
- A new check needs a test with a good, a faulty and a missing structure, and a row in [docs/checks.md](docs/checks.md).
- A new library needs a licence that fits Apache-2.0, a line in [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt) and a good
  reason.
- Add a line under *Unreleased* in [CHANGELOG.md](CHANGELOG.md).

By contributing you agree that your work is licensed under the [Apache License 2.0](LICENSE).
