#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "usage: $0 <package, e.g. com.marvinformatics.libgit4j.libgit4j-api> <version>" >&2
  echo "  prints true if GitHub Packages has that version of the repository owner's Maven package," >&2
  echo "  false if it has not or the package does not exist; fails on any other answer" >&2
  exit 2
fi

errors="$(mktemp)"
trap 'rm -f "${errors}"' EXIT
if ! versions="$(gh api --paginate "orgs/${GITHUB_REPOSITORY_OWNER}/packages/maven/$1/versions" --jq '.[].name' 2> "${errors}")"; then
  if grep -q 'HTTP 404' "${errors}"; then
    echo false
    exit 0
  fi
  echo "::error::GitHub Packages did not answer for $1 $2, so whether it is published is unknown: $(cat "${errors}")" >&2
  exit 1
fi
if grep -qxF "$2" <<< "${versions}"; then
  echo true
else
  echo false
fi
