#!/usr/bin/env bash
set -euo pipefail

prefix=maven-repository-
current="$(.github/scripts/maven-repository-key.sh "${DEPENDENCY_ASSEMBLED:-false}")"
cutoff="$(date -u -d '1 day ago' +%Y-%m-%dT%H:%M:%SZ)"
caches="$(gh api --paginate "repos/${GITHUB_REPOSITORY}/actions/caches?ref=refs/heads/main&key=${prefix}&per_page=100" \
  --jq '.actions_caches[] | [.id, .key, .created_at] | @tsv' | sort -t $'\t' -k 3,3r)"
if ! grep -qxF "${current}" <<<"$(cut -f2 <<<"${caches}")"; then
  echo "::notice::${current} is not saved on main, so the caches it would supersede stay"
  exit 0
fi
superseded_at=""
while IFS=$'\t' read -r id key created_at; do
  if [[ ! "${key}" =~ ^"${prefix}"[0-9a-f]{64}(-assembled)?$ ]]; then
    continue
  fi
  if [[ "${key}" != "${current}" && -n "${superseded_at}" && "${superseded_at}" < "${cutoff}" ]]; then
    echo "Deleting ${key}, superseded at ${superseded_at}"
    gh api -X DELETE "repos/${GITHUB_REPOSITORY}/actions/caches/${id}"
  elif [[ "${key}" != "${current}" ]]; then
    echo "Keeping ${key} for a day after ${superseded_at}, for runs that looked it up before it was superseded"
  fi
  superseded_at="${created_at}"
done <<<"${caches}"
