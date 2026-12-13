#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "usage: $0 <libgit4j-libgit2 jar> <mvnw>" >&2
  echo "  runs the libgit2 module's binding tests against the classes and libraries in the jar," >&2
  echo "  so each platform tests the bindings that ship rather than the ones it generated;" >&2
  echo "  with TESTS_ON_ALPINE=true, the tests run on Alpine, against the musl libgit2" >&2
  exit 2
fi

jar="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
mvnw="$2"
run=()
if [[ "${TESTS_ON_ALPINE:-false}" == true ]]; then
  run=("$(dirname "$0")/on-alpine.sh")
fi

"${mvnw}" -B -ntp -Plibgit2 -pl libgit2 test-compile -Dlibgit2.native.skip
(cd libgit2/target/classes && jar xf "${jar}")
${run[@]+"${run[@]}"} "${mvnw}" -B -ntp -Plibgit2 -pl libgit2 surefire:test -Dlibgit2.native.skip
