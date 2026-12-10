#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "usage: $0 <libgit4j-libgit2 version>" >&2
  echo "  prints true if the libgit2-v<version> GitHub release exists, false otherwise;" >&2
  echo "  main creates that release from the jar it fetched back from Maven Central, so it proves" >&2
  echo "  the version is published without asking Maven Central, which rate-limits CI runners" >&2
  exit 2
fi

tags="$(gh release list --limit 1000 --json tagName --jq '.[].tagName')"
if grep -qxF "libgit2-v$1" <<< "${tags}"; then
  echo true
else
  echo false
fi
