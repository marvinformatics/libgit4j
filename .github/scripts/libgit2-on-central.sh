#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "usage: $0 <libgit4j-libgit2 version>" >&2
  echo "  prints true if Maven Central has that version, false if it answers 404;" >&2
  echo "  fails on any other answer, such as a 429, rather than guessing" >&2
  exit 2
fi

version="$1"
url="https://repo1.maven.org/maven2/com/marvinformatics/libgit4j/libgit4j-libgit2/${version}/libgit4j-libgit2-${version}.pom"
status="$(curl -sIL --retry 3 -o /dev/null -w '%{http_code}' "${url}")"
case "${status}" in
  200) echo true ;;
  404) echo false ;;
  *)
    echo "::error::Maven Central answered HTTP ${status} for libgit4j-libgit2 ${version}, so whether it is published is unknown." >&2
    exit 1
    ;;
esac
