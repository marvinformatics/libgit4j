#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <dir> <artifactId> <version>" >&2
  echo "  fails unless the version's .jar, -sources.jar, -javadoc.jar and .pom in dir each have a .asc" >&2
  echo "  next to them holding a valid signature by the release key" >&2
  exit 2
fi

dir="$1" artifact="$2" version="$3"
signing_key=B1EA4447FF33A22FCB78025A1CF2EDF989937CEA
GNUPGHOME="$(mktemp -d)"
export GNUPGHOME
gpg --batch --quiet --keyserver hkps://keys.openpgp.org --recv-keys "${signing_key}"

for suffix in .jar -sources.jar -javadoc.jar .pom; do
  file="${dir}/${artifact}-${version}${suffix}"
  if ! gpg --batch --status-fd 1 --verify "${file}.asc" "${file}" 2> /dev/null \
      | awk -v key="${signing_key}" '$2 == "VALIDSIG" && $NF == key { found = 1 } END { exit !found }'; then
    echo "::error::$(basename "${file}") has no valid signature by ${signing_key} in $(basename "${file}").asc." >&2
    exit 1
  fi
done
echo "every file of ${artifact} ${version} is signed by ${signing_key}"
