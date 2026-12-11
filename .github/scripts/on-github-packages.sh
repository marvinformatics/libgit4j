#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints true if this repository's GitHub Packages Maven registry serves that version's POM," >&2
  echo "  false if it answers 404; fails on any other answer; needs GITHUB_TOKEN and GITHUB_REPOSITORY" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
: "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
url="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${group//.//}/${artifact}/${version}/${artifact}-${version}.pom"
status="$(curl -sS -o /dev/null -w '%{http_code}' --retry 3 -u "token:${GITHUB_TOKEN}" "${url}")"
case "${status}" in
  200) echo true ;;
  404) echo false ;;
  *)
    echo "::error::GitHub Packages answered HTTP ${status} for ${group}:${artifact}:${version}, so whether it is published is unknown." >&2
    exit 1
    ;;
esac
