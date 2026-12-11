#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
  echo "usage: $0 <dir with the artifact's .jar, -sources.jar, -javadoc.jar and .pom> <groupId> <artifactId> <version>" >&2
  echo "  uploads the files as they are to this repository's GitHub Packages Maven registry; the caller first" >&2
  echo "  checks with on-github-packages.sh that it lacks the version, as a version cannot be uploaded twice;" >&2
  echo "  needs GITHUB_TOKEN, GITHUB_REPOSITORY and the github server in settings.xml, as setup-java writes it" >&2
  exit 2
fi

files="$1" artifact="$3" version="$4"

base="${files}/${artifact}-${version}"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  test -f "${base}${suffix}" || { echo "missing ${base}${suffix}" >&2; exit 1; }
done

./mvnw -B -ntp -N deploy:deploy-file -DrepositoryId=github -Durl="https://maven.pkg.github.com/${GITHUB_REPOSITORY}" \
  -Dfile="${base}.jar" -Dsources="${base}-sources.jar" -Djavadoc="${base}-javadoc.jar" -DpomFile="${base}.pom"
