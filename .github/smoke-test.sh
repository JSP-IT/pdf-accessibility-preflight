#!/usr/bin/env bash
# Unpacks the package of this system in dist/ to an empty folder and tries the command line in it.
# Usage: .github/smoke-test.sh   (from the root of the repository, after ./gradlew packageApp)
set -euo pipefail

folder=$(mktemp -d)
trap 'rm -rf "$folder"' EXIT
package=$(ls dist/pdf-accessibility-preflight-*)
echo "Package: $package"
case "$package" in
  # Git Bash has no unzip, but the tar of Windows opens zip files too.
  *.zip) "$SYSTEMROOT/System32/tar.exe" -xf "$package" -C "$(cygpath -w "$folder")" ;;
  *) tar -xzf "$package" -C "$folder" ;;
esac
tool=$(find "$folder" -type f \( -name pdf-preflight -o -name pdf-preflight.exe \) | head -n 1)
test -n "$tool"
find "$folder" -name THIRD-PARTY-NOTICES.txt | grep -q .

# Nothing of the Java on this computer may help.
unset JAVA_HOME

expect() {
  local wanted=$1 code=0
  shift
  "$tool" "$@" > "$folder/out.txt" 2> "$folder/err.txt" || code=$?
  if [ "$code" != "$wanted" ]; then
    echo "::error::pdf-preflight $* ended with $code and not $wanted"
    cat "$folder/out.txt" "$folder/err.txt"
    exit 1
  fi
  echo "ok: pdf-preflight $* -> $code"
}

expect 0 --version
version=$(sed -nE 's/^ *version = "(.*)"/\1/p' build.gradle.kts)
grep -q "$version" "$folder/out.txt"
expect 0 --fail-on warning examples/accessible-structure.pdf
expect 1 examples/faulty-tags.pdf
expect 1 examples/untagged.pdf
expect 3 README.md
expect 2 --no-such-option
expect 1 --html "$folder/report.html" --json "$folder/report.json" --format none examples
grep -q 'A person must review it' "$folder/report.html"
grep -q '"format": "pdf-accessibility-preflight/1"' "$folder/report.json"
