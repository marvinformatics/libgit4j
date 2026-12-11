#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  writes on-central, on-github-packages and source to GITHUB_OUTPUT. source names where every" >&2
  echo "  registry and the GitHub release take the version's files from, so all of them hold the same bytes:" >&2
  echo "  central or github-packages, whichever already has it, Central first, else build;" >&2
  echo "  needs GITHUB_TOKEN, GITHUB_REPOSITORY and GITHUB_OUTPUT" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
script_dir="$(dirname "$0")"
on_central="$("${script_dir}/on-central.sh" "${group}" "${artifact}" "${version}")"
on_github_packages="$("${script_dir}/on-github-packages.sh" "${group}" "${artifact}" "${version}")"
source=build
if [[ "${on_central}" == true ]]; then
  source=central
elif [[ "${on_github_packages}" == true ]]; then
  source=github-packages
fi
echo "${group}:${artifact}:${version}: on Maven Central: ${on_central}, on GitHub Packages: ${on_github_packages}, files from: ${source}"
{
  echo "on-central=${on_central}"
  echo "on-github-packages=${on_github_packages}"
  echo "source=${source}"
} >> "${GITHUB_OUTPUT}"
