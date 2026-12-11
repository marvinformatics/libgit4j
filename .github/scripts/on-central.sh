#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints true if Maven Central has that version, false if it answers 404;" >&2
  echo "  fails on any other answer, such as a 429, rather than guessing" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
url="https://repo1.maven.org/maven2/${group//.//}/${artifact}/${version}/${artifact}-${version}.pom"
status="$(curl -sIL --retry 3 -o /dev/null -w '%{http_code}' "${url}")"
case "${status}" in
  200) echo true ;;
  404) echo false ;;
  *)
    echo "::error::Maven Central answered HTTP ${status} for ${group}:${artifact}:${version}, so whether it is published is unknown." >&2
    exit 1
    ;;
esac
