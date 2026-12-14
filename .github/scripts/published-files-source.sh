#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  writes on-central, complete (both registries have every file and signature) and source to" >&2
  echo "  GITHUB_OUTPUT. source names where every registry and the GitHub release take the version's" >&2
  echo "  files from, so all of them hold the same bytes: central or github-packages, whichever already" >&2
  echo "  has it, Central first, else build;" >&2
  echo "  needs GITHUB_TOKEN, GITHUB_REPOSITORY, GITHUB_OUTPUT, CENTRAL_TOKEN_USERNAME and CENTRAL_TOKEN_PASSWORD" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
script_dir="$(dirname "$0")"
. "${script_dir}/registry-curl.sh"
on_central="$("${script_dir}/on-central.sh" "${group}" "${artifact}" "${version}")"
on_github_packages="$("${script_dir}/on-github-packages.sh" "${group}" "${artifact}" "${version}")"
source=build
if [[ "${on_central}" == true ]]; then
  source=central
elif [[ "${on_github_packages}" == true ]]; then
  source=github-packages
fi
complete=false
if [[ "${on_central}" == true && "${on_github_packages}" == true ]]; then
  complete=true
  base="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${group//.//}/${artifact}/${version}/${artifact}-${version}"
  for suffix in .jar -sources.jar -javadoc.jar .pom; do
    status="$(registry_curl -sS -o /dev/null -w '%{http_code}' -u "token:${GITHUB_TOKEN}" "${base}${suffix}.asc")"
    case "${status}" in
      200 | 302) ;;
      404) complete=false ;;
      *)
        echo "::error::GitHub Packages answered HTTP ${status} for ${artifact}-${version}${suffix}.asc." >&2
        exit 1
        ;;
    esac
  done
fi
echo "${group}:${artifact}:${version}: on Maven Central: ${on_central}, on GitHub Packages: ${on_github_packages}, signed on both: ${complete}, files from: ${source}"
{
  echo "on-central=${on_central}"
  echo "complete=${complete}"
  echo "source=${source}"
} >> "${GITHUB_OUTPUT}"
