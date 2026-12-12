#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 0 ]]; then
  echo "usage: git diff --name-only --no-renames <base> <head> | $0" >&2
  exit 2
fi

changed="$(grep -v '^$' || true)"
needs_build="$(grep -v -E '\.md$' <<<"${changed}" || true)
$(grep -E '^(docs/(introduction|examples|advanced)\.md|libgit2/)' <<<"${changed}" || true)"

if [[ -z "${changed}" || -n "${needs_build//$'\n'/}" ]]; then
  echo false
else
  echo true
fi
