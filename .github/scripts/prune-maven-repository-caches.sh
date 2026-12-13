#!/usr/bin/env bash
set -euo pipefail

prefix=maven-repository-
current="$(.github/scripts/maven-repository-key.sh)"
caches="$(gh api --paginate "repos/${GITHUB_REPOSITORY}/actions/caches?ref=refs/heads/main&key=${prefix}&per_page=100" \
  --jq '.actions_caches[] | [.id, .key] | @tsv')"
if ! grep -qxF "${current}" <<<"$(cut -f2 <<<"${caches}")"; then
  echo "::notice::${current} is not saved on main, so the caches it would supersede stay"
  exit 0
fi
while IFS=$'\t' read -r id key; do
  if [[ "${key}" =~ ^"${prefix}"[0-9a-f]{64}$ && "${key}" != "${current}" ]]; then
    echo "Deleting ${key}"
    gh api -X DELETE "repos/${GITHUB_REPOSITORY}/actions/caches/${id}"
  fi
done <<<"${caches}"
