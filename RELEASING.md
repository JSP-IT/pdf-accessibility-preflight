# Releasing

Only a maintainer releases, and only after the change is reviewed and merged. Nothing is published from branches or pull requests.

1. In a pull request: the version in `build.gradle.kts`, the date in `CHANGELOG.md`, `.github/release-notes-vX.Y.Z.md`, and the status
   in `README.md` and `SECURITY.md`. CI checks that the version, the changelog and the release notes agree.
2. Try the packages of that pull request (workflow artifacts `package-…`) on Windows, macOS and Linux: open the examples in the
   window, save a report, and run the command line.
3. Merge, then push the tag from `main`:

   ```sh
   git switch main && git pull --ff-only
   git tag -a vX.Y.Z -m "PDF Accessibility Preflight X.Y.Z" && git push origin vX.Y.Z
   ```

4. The Release workflow tests, makes the packages on their own systems and creates a **draft** release with `SHA256SUMS`.
5. Look at the draft, download one package, compare its checksum and start it. Then publish the draft.

The packages are not signed with a certificate of Microsoft or Apple. The release notes tell so.
