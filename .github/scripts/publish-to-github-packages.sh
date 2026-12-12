#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
  echo "usage: $0 <dir with the artifact's .jar, -sources.jar, -javadoc.jar and .pom and their .asc> <groupId> <artifactId> <version>" >&2
  echo "  uploads the files as they are to this repository's GitHub Packages Maven registry: the whole version" >&2
  echo "  if the registry lacks it, else only the .asc it lacks, as it refuses to replace a file; then fails" >&2
  echo "  unless it serves exactly these bytes; needs GITHUB_TOKEN, GITHUB_REPOSITORY and the github server" >&2
  echo "  in settings.xml, as setup-java writes it" >&2
  exit 2
fi

files="$1" group="$2" artifact="$3" version="$4"
: "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
script_dir="$(dirname "$0")"
. "${script_dir}/registry-curl.sh"
"${script_dir}/verify-signatures.sh" "${files}" "${artifact}" "${version}"
local_base="${files}/${artifact}-${version}"
remote_base="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${group//.//}/${artifact}/${version}/${artifact}-${version}"

if [[ "$("${script_dir}/on-github-packages.sh" "${group}" "${artifact}" "${version}")" == false ]]; then
  ./mvnw -B -ntp -N deploy:deploy-file -DrepositoryId=github -Durl="https://maven.pkg.github.com/${GITHUB_REPOSITORY}" \
    -Dfile="${local_base}.jar" -Dsources="${local_base}-sources.jar" -Djavadoc="${local_base}-javadoc.jar" -DpomFile="${local_base}.pom"
fi

served="$(mktemp)"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  for file in "${suffix}" "${suffix}.asc"; do
    status="$(registry_curl -sL -u "token:${GITHUB_TOKEN}" -o "${served}" -w '%{http_code}' "${remote_base}${file}")"
    if [[ "${status}" == 404 && "${file}" == *.asc ]]; then
      registry_curl -sS --fail-with-body -u "token:${GITHUB_TOKEN}" --upload-file "${local_base}${file}" "${remote_base}${file}"
      echo
      status="$(registry_curl -sL -u "token:${GITHUB_TOKEN}" -o "${served}" -w '%{http_code}' "${remote_base}${file}")"
    fi
    if [[ "${status}" != 200 ]] || ! cmp -s "${served}" "${local_base}${file}"; then
      echo "::error::GitHub Packages answers HTTP ${status} for ${artifact}-${version}${file}, or serves other bytes than were published." >&2
      exit 1
    fi
  done
done
echo "GitHub Packages serves every file and signature of ${group}:${artifact}:${version} as published"
