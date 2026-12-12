#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints true if this repository's GitHub Packages Maven registry serves that version's jar, POM," >&2
  echo "  sources and javadoc, false if it serves none of them; fails if it serves only some, or on any" >&2
  echo "  answer but 200, 302 (a redirect to the stored file) and 404; needs GITHUB_TOKEN and GITHUB_REPOSITORY" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
: "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
. "$(dirname "$0")/registry-curl.sh"
base="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${group//.//}/${artifact}/${version}/${artifact}-${version}"
present=() missing=()
for suffix in .jar .pom -sources.jar -javadoc.jar; do
  file="${artifact}-${version}${suffix}"
  status="$(registry_curl -sS -o /dev/null -w '%{http_code}' -u "token:${GITHUB_TOKEN}" "${base}${suffix}")"
  case "${status}" in
    200 | 302) present+=("${file}") ;;
    404) missing+=("${file}") ;;
    *)
      echo "::error::GitHub Packages answered HTTP ${status} for ${file}, so whether it is published is unknown." >&2
      exit 1
      ;;
  esac
done
if [[ ${#missing[@]} -eq 0 ]]; then
  echo true
elif [[ ${#present[@]} -eq 0 ]]; then
  echo false
else
  echo "::error::GitHub Packages has only part of ${group}:${artifact}:${version}; missing: ${missing[*]}. Delete that version from the package and run again." >&2
  exit 1
fi
