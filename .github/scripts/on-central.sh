#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints true if Maven Central has that version's POM, false if not, from one request for the" >&2
  echo "  version's directory page; fails on any answer but 200 and 404, such as a 429 that outlasts" >&2
  echo "  registry_curl's retries, rather than guessing" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
files="$("$(dirname "$0")/central-files.sh" "${group}" "${artifact}" "${version}")"
if grep -qxF "${artifact}-${version}.pom" <<< "${files}"; then
  echo true
else
  echo false
fi
