#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "usage: $0 <libgit4j-libgit2 jar> <mvnw>" >&2
  echo "  runs the libgit2 module's binding tests against the classes and libraries in the jar," >&2
  echo "  so each platform tests the bindings that ship rather than the ones it generated" >&2
  exit 2
fi

jar="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
mvnw="$2"

"${mvnw}" -B -ntp -Plibgit2 -pl libgit2 test-compile -Dlibgit2.native.skip
(cd libgit2/target/classes && jar xf "${jar}")
"${mvnw}" -B -ntp -Plibgit2 -pl libgit2 surefire:test -Dlibgit2.native.skip
