#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints true if Maven Central has that version, false if not and no deployment of it is under way," >&2
  echo "  as central-state.sh reads it from the Central Publisher API; fails while a deployment of it has not" >&2
  echo "  finished, or on any error, rather than guessing, so nothing uploads it twice;" >&2
  echo "  needs CENTRAL_TOKEN_USERNAME and CENTRAL_TOKEN_PASSWORD" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
state="$("$(dirname "$0")/central-state.sh" "${group}" "${artifact}" "${version}")"
case "${state}" in
  published) echo true ;;
  absent) echo false ;;
  *)
    echo "::error::A Central deployment of ${group}:${artifact}:${version} has not finished, so whether to upload it is unknown; run this again once it has." >&2
    exit 1
    ;;
esac
