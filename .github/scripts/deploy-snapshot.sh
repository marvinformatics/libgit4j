#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <dir with the artifact's .jar, -sources.jar, -javadoc.jar and .pom> <artifactId> <version ending in -SNAPSHOT>" >&2
  echo "  deploys the files, unsigned, as a new timestamped snapshot to this repository's GitHub Packages Maven" >&2
  echo "  registry; needs GITHUB_TOKEN, GITHUB_REPOSITORY and the github server in settings.xml, as setup-java writes it" >&2
  exit 2
fi

files="$1" artifact="$2" version="$3"
: "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
if [[ "${version}" != *-SNAPSHOT ]]; then
  echo "::error::${artifact} ${version} is not a snapshot; releases go through publish.yml, signed, to both registries." >&2
  exit 1
fi
base="${files}/${artifact}-${version}"
./mvnw -B -ntp -N deploy:deploy-file -DrepositoryId=github -Durl="https://maven.pkg.github.com/${GITHUB_REPOSITORY}" \
  -Dfile="${base}.jar" -Dsources="${base}-sources.jar" -Djavadoc="${base}-javadoc.jar" -DpomFile="${base}.pom"
