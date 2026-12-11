#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
  echo "usage: $0 <dir with the artifact's .jar, -sources.jar, -javadoc.jar and .pom> <groupId> <artifactId> <version>" >&2
  echo "  uploads the files as they are to this repository's GitHub Packages Maven registry, unless it has the version;" >&2
  echo "  needs GITHUB_TOKEN, GITHUB_REPOSITORY and the github server in settings.xml, as setup-java writes it" >&2
  exit 2
fi

files="$1" group="$2" artifact="$3" version="$4"
script_dir="$(dirname "$0")"

if [[ "$("${script_dir}/on-github-packages.sh" "${group}" "${artifact}" "${version}")" == true ]]; then
  echo "${group}:${artifact}:${version} is already on GitHub Packages"
  exit 0
fi

base="${files}/${artifact}-${version}"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  test -f "${base}${suffix}" || { echo "missing ${base}${suffix}" >&2; exit 1; }
done

log="$(mktemp)"
trap 'rm -f "${log}"' EXIT
if ./mvnw -B -ntp -N deploy:deploy-file -DrepositoryId=github -Durl="https://maven.pkg.github.com/${GITHUB_REPOSITORY}" \
    -Dfile="${base}.jar" -Dsources="${base}-sources.jar" -Djavadoc="${base}-javadoc.jar" -DpomFile="${base}.pom" \
    2>&1 | tee "${log}"; then
  exit 0
fi
if grep -q 'HTTP Status: 409' "${log}"; then
  echo "${group}:${artifact}:${version} was published to GitHub Packages meanwhile"
  exit 0
fi
exit 1
