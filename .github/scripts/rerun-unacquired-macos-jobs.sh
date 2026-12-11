#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <repository> <run id> <run attempt>" >&2
  echo "  re-runs, with its dependent jobs, one macOS job of that attempt that GitHub cancelled because no" >&2
  echo "  hosted runner ever picked it up, unless the run already has MAX_ATTEMPTS (default 4) attempts;" >&2
  echo "  any other failure, a test failure included, is left alone; DRY_RUN=true only prints the decision" >&2
  exit 2
fi

repository="$1" run_id="$2" attempt="$3"
max_attempts="${MAX_ATTEMPTS:-4}"
unacquired='The job was not acquired by Runner'

latest="$(gh api "repos/${repository}/actions/runs/${run_id}" --jq .run_attempt)"
if [[ "${latest}" != "${attempt}" ]]; then
  echo "Attempt ${attempt} is not the latest (${latest}); someone already re-ran it"
  exit 0
fi

jobs="$(gh api --paginate "repos/${repository}/actions/runs/${run_id}/attempts/${attempt}/jobs" \
  --jq '.jobs[] | select(.conclusion == "cancelled" and (.runner_id // 0) == 0 and (.steps | length) == 0
    and any(.labels[]; startswith("macos"))) | "\(.id)\t\(.name)"')"
if [[ -z "${jobs}" ]]; then
  echo "No macOS job of attempt ${attempt} went without a runner"
  exit 0
fi

while IFS=$'\t' read -r job_id job_name; do
  messages="$(gh api "repos/${repository}/check-runs/${job_id}/annotations" --jq '.[].message')"
  if ! grep -qF "${unacquired}" <<< "${messages}"; then
    echo "${job_name} was cancelled before it started, but not for want of a runner; leaving it"
    continue
  fi
  if (( attempt >= max_attempts )); then
    echo "::warning::${job_name} never got a macOS runner, and the run already has ${attempt} attempts; not re-running it again"
    exit 0
  fi
  echo "${job_name} never got a macOS runner (${unacquired}); re-running it and its dependent jobs"
  if [[ "${DRY_RUN:-false}" != true ]]; then
    gh api -X POST "repos/${repository}/actions/jobs/${job_id}/rerun" --silent
  fi
  exit 0
done <<< "${jobs}"
