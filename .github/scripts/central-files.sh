#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints the name of every file Maven Central has for that version, one per line, read from the" >&2
  echo "  version's directory page in a single request; prints nothing if Central answers 404; fails on any" >&2
  echo "  other answer, such as a 429 that outlasts registry_curl's retries, rather than guessing" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
. "$(dirname "$0")/registry-curl.sh"
url="https://repo1.maven.org/maven2/${group//.//}/${artifact}/${version}/"
page="$(mktemp)"
trap 'rm -f "${page}"' EXIT
status="$(registry_curl -sL -o "${page}" -w '%{http_code}' "${url}")"
case "${status}" in
  200)
    if ! grep -o 'href="[^"/]*"' "${page}" | sed -e 's/^href="//' -e 's/"$//'; then
      echo "::error::Maven Central answered ${url} with a page that lists no files." >&2
      exit 1
    fi
    ;;
  404) ;;
  *)
    echo "::error::Maven Central answered HTTP ${status} for ${group}:${artifact}:${version}, so what it has is unknown." >&2
    exit 1
    ;;
esac
